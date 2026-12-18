package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.dtos.events.JobExtractionRequestedEventDTO;
import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import com.applyflow.job_service.dtos.response.JobCaptureResponse;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.entities.JobCaptureEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.kafka.producer.JobEventPublisher;
import com.applyflow.job_service.mappers.JobCaptureMapper;
import com.applyflow.job_service.mappers.JobQueryMapper;
import com.applyflow.job_service.repositories.JobCaptureRepository;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.SavedJobRepository;
import com.applyflow.job_service.services.JobCaptureService;
import com.applyflow.job_service.utils.JobCaptureNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobCaptureServiceImpl implements JobCaptureService {

    private final JobCaptureRepository jobCaptureRepository;
    private final JobPostingRepository jobPostingRepository;
    private final SavedJobRepository savedJobRepository;
    private final JobCaptureMapper jobCaptureMapper;
    private final JobQueryMapper jobQueryMapper;
    private final JobCaptureNormalizer normalizer;
    private final JobEventPublisher jobEventPublisher;
    private final TransactionTemplate transactionTemplate;

    private record CaptureTxResult(
            JobCaptureResponse response,
            JobExtractionRequestedEventDTO event,
            Long postingId,
            Long captureId,
            Long savedJobId
    ) {}

    @Override
    public JobCaptureResponse captureJob(
            JobCaptureRequest request,
            Long authenticatedUserId,
            String idempotencyKey
    ) {
        normalizer.validateCaptureInput(authenticatedUserId, request);

        String canonicalUrl = normalizer.normalizeUrl(request.pageUrl());
        String urlHash = normalizer.computeUrlHash(canonicalUrl);
        String rawIdempotencyKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey
                : request.idempotencyKey();
        String resolvedIdempotencyKey = normalizer.resolveIdempotencyKey(
                rawIdempotencyKey, authenticatedUserId, urlHash
        );
        String contentHash = normalizer.computeContentHash(request.rawText());
        String rawTextHash = normalizer.computeRawTextHash(request.rawText());
        String sourceDomain = normalizer.extractSourceDomain(canonicalUrl);
        boolean shouldSaveJob = request.saveJob() == null || request.saveJob();

        // 1. Duplicate check (idempotencyKey -> urlHash -> contentHash)
        JobCaptureResponse duplicateResponse = transactionTemplate.execute(status -> {
            Optional<JobCaptureEntity> byKey = jobCaptureRepository.findByIdempotencyKey(resolvedIdempotencyKey);
            if (byKey.isPresent()) {
                JobCaptureEntity existingCapture = byKey.get();
                if (existingCapture.getUserId() != null && !existingCapture.getUserId().equals(authenticatedUserId)) {
                    throw new IllegalArgumentException("Idempotency key belongs to another user");
                }
                return handleDuplicate(
                        request, authenticatedUserId, existingCapture.getJobPosting(),
                        existingCapture, rawTextHash, resolvedIdempotencyKey, shouldSaveJob
                );
            }

            Optional<JobPostingEntity> byHash = jobPostingRepository.findByUrlHash(urlHash);
            if (byHash.isEmpty()) {
                byHash = jobPostingRepository.findFirstByContentHashOrderByCreatedAtAsc(contentHash);
            }
            if (byHash.isEmpty()) {
                return null;
            }

            return handleDuplicate(
                    request, authenticatedUserId, byHash.get(),
                    null, rawTextHash, resolvedIdempotencyKey, shouldSaveJob
            );
        });

        if (duplicateResponse != null) {
            return duplicateResponse;
        }

        // 2. Save new job posting + capture + saved job in DB
        CaptureTxResult txResult = transactionTemplate.execute(status -> {
            // quotaKey null rakha hai taaki existing JobCaptureMapper bina change kiye compile ho
            JobPostingEntity newPosting = jobCaptureMapper.toPendingJobPostingEntity(
                    request, canonicalUrl, urlHash, contentHash,
                    sourceDomain, null, ExtractionStatus.PENDING
            );
            newPosting.setExtractionAttemptCount(1);
            newPosting = jobPostingRepository.save(newPosting);

            JobCaptureEntity newCapture = jobCaptureRepository.save(
                    jobCaptureMapper.toJobCaptureEntity(
                            request, authenticatedUserId, newPosting,
                            rawTextHash, resolvedIdempotencyKey, ExtractionStatus.PENDING
                    )
            );

            Long savedJobId = null;
            if (shouldSaveJob) {
                SavedJobEntity savedJob = savedJobRepository.save(
                        jobCaptureMapper.toSavedJobEntity(
                                authenticatedUserId, newPosting, newCapture.getId(), SavedJobStatus.SAVED
                        )
                );
                savedJobId = savedJob.getId();
            }

            return new CaptureTxResult(
                    jobCaptureMapper.toCaptureResponse(newCapture, newPosting, savedJobId, false),
                    jobCaptureMapper.toExtractionRequestedEvent(newCapture, newPosting),
                    newPosting.getId(),
                    newCapture.getId(),
                    savedJobId
            );
        });

        if (txResult == null) {
            throw new IllegalStateException("Failed to save job capture");
        }

        // 3. Publish Kafka event outside DB transaction; rollback DB rows if publish fails
        try {
            jobEventPublisher.publishJobExtractionRequested(txResult.event());
        } catch (Exception ex) {
            deleteCapturedRecords(txResult.savedJobId(), txResult.captureId(), txResult.postingId());
            throw ex;
        }

        return txResult.response();
    }

    @Override
    public JobExtractionStatusResponse getCaptureStatus(Long authenticatedUserId, Long jobCaptureId) {
        if (authenticatedUserId == null || authenticatedUserId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        if (jobCaptureId == null || jobCaptureId <= 0) {
            throw new IllegalArgumentException("Valid jobCaptureId is required");
        }

        return transactionTemplate.execute(status -> {
            JobCaptureEntity capture = jobCaptureRepository.findById(jobCaptureId)
                    .orElseThrow(() -> new ResourceNotFoundException("Job capture not found with id: " + jobCaptureId));

            JobPostingEntity posting = capture.getJobPosting();
            if (posting == null) {
                throw new ResourceNotFoundException("Job posting not found for capture id: " + jobCaptureId);
            }

            boolean hasAccess = authenticatedUserId.equals(capture.getUserId())
                    || savedJobRepository.findByUserIdAndJobPostingId(authenticatedUserId, posting.getId()).isPresent();
            if (!hasAccess) {
                throw new ResourceNotFoundException("Job capture not found with id: " + jobCaptureId);
            }

            ExtractionStatus liveStatus = posting.getExtractionStatus() != null
                    ? posting.getExtractionStatus()
                    : ExtractionStatus.PENDING;

            if (capture.getCaptureStatus() != liveStatus) {
                capture.setCaptureStatus(liveStatus);
                jobCaptureRepository.save(capture);
            }

            return jobQueryMapper.toExtractionStatusResponse(posting);
        });
    }

    @Override
    public JobExtractionStatusResponse triggerManualExtraction(Long authenticatedUserId, Long jobPostingId) {
        if (authenticatedUserId == null || authenticatedUserId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        if (jobPostingId == null || jobPostingId <= 0) {
            throw new IllegalArgumentException("Valid jobPostingId is required");
        }

        record ManualTxResult(
                JobExtractionRequestedEventDTO event,
                JobExtractionStatusResponse response,
                Long captureId,
                ExtractionStatus prevPostingStatus,
                int prevAttempts,
                String prevError,
                ExtractionStatus prevCaptureStatus
        ) {}

        ManualTxResult result = transactionTemplate.execute(status -> {
            JobPostingEntity posting = jobPostingRepository.findById(jobPostingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

            boolean hasAccess = savedJobRepository.findByUserIdAndJobPostingId(authenticatedUserId, jobPostingId).isPresent()
                    || jobCaptureRepository.findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId)
                    .map(c -> authenticatedUserId.equals(c.getUserId()))
                    .orElse(false);
            if (!hasAccess) {
                throw new ResourceNotFoundException("Job posting not found with id: " + jobPostingId);
            }

            if (isCompletedOrInFlight(posting.getExtractionStatus())) {
                return new ManualTxResult(
                        null, jobQueryMapper.toExtractionStatusResponse(posting),
                        null, null, 0, null, null
                );
            }

            ExtractionStatus prevPostingStatus = posting.getExtractionStatus();
            int prevAttempts = Optional.ofNullable(posting.getExtractionAttemptCount()).orElse(0);
            String prevError = posting.getExtractionErrorMessage();

            posting.setExtractionStatus(ExtractionStatus.PENDING);
            posting.setExtractionAttemptCount(prevAttempts + 1);
            posting.setExtractionErrorMessage(null);
            posting = jobPostingRepository.save(posting);

            JobCaptureEntity capture = jobCaptureRepository
                    .findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Job capture not found for posting id: " + jobPostingId));

            ExtractionStatus prevCaptureStatus = capture.getCaptureStatus();
            capture.setCaptureStatus(ExtractionStatus.PENDING);
            capture = jobCaptureRepository.save(capture);

            return new ManualTxResult(
                    jobCaptureMapper.toExtractionRequestedEvent(capture, posting),
                    jobQueryMapper.toExtractionStatusResponse(posting),
                    capture.getId(),
                    prevPostingStatus,
                    prevAttempts,
                    prevError,
                    prevCaptureStatus
            );
        });

        if (result == null) {
            throw new IllegalStateException("Failed to trigger extraction for jobPostingId: " + jobPostingId);
        }
        if (result.event() == null) {
            return result.response();
        }

        try {
            jobEventPublisher.publishJobExtractionRequested(result.event());
        } catch (Exception ex) {
            rollbackManualExtraction(
                    jobPostingId,
                    result.captureId(),
                    result.prevPostingStatus(),
                    result.prevAttempts(),
                    result.prevError(),
                    result.prevCaptureStatus()
            );
            throw ex;
        }

        return result.response();
    }

    private JobCaptureResponse handleDuplicate(
            JobCaptureRequest request,
            Long authenticatedUserId,
            JobPostingEntity existingPosting,
            JobCaptureEntity existingCapture,
            String rawTextHash,
            String resolvedIdempotencyKey,
            boolean shouldSaveJob
    ) {
        if (existingPosting == null) {
            return jobCaptureMapper.toCaptureResponse(existingCapture, null, null, true);
        }

        ExtractionStatus currentStatus = existingPosting.getExtractionStatus() != null
                ? existingPosting.getExtractionStatus()
                : ExtractionStatus.PENDING;

        // Duplicate capture: naya row mat banao, sirf attempt count badhao
        // (Agar future mein strict network-retry idempotency chahiye ho toh explicit key par skip kar sakte ho)
        int attempts = Optional.ofNullable(existingPosting.getExtractionAttemptCount()).orElse(0);
        existingPosting.setExtractionAttemptCount(attempts + 1);
        JobPostingEntity posting = jobPostingRepository.save(existingPosting);

        JobCaptureEntity capture = existingCapture;
        if (capture == null) {
            capture = jobCaptureRepository
                    .findFirstByJobPostingIdOrderByCapturedAtDesc(posting.getId())
                    .orElseGet(() -> jobCaptureRepository.save(
                            jobCaptureMapper.toJobCaptureEntity(
                                    request, authenticatedUserId, posting,
                                    rawTextHash, resolvedIdempotencyKey, currentStatus
                            )
                    ));
        }

        if (capture.getCaptureStatus() != currentStatus) {
            capture.setCaptureStatus(currentStatus);
            capture = jobCaptureRepository.save(capture);
        }

        Long savedJobId = null;
        Optional<SavedJobEntity> existingSaved = savedJobRepository
                .findByUserIdAndJobPostingId(authenticatedUserId, posting.getId());
        if (existingSaved.isPresent()) {
            savedJobId = existingSaved.get().getId();
        } else if (shouldSaveJob) {
            savedJobId = savedJobRepository.save(
                    jobCaptureMapper.toSavedJobEntity(
                            authenticatedUserId, posting, capture.getId(), SavedJobStatus.SAVED
                    )
            ).getId();
        }

        return jobCaptureMapper.toCaptureResponse(capture, posting, savedJobId, true);
    }

    private boolean isCompletedOrInFlight(ExtractionStatus status) {
        return status == ExtractionStatus.COMPLETED
                || status == ExtractionStatus.PENDING
                || status == ExtractionStatus.PROCESSING;
    }

    private void deleteCapturedRecords(Long savedJobId, Long captureId, Long postingId) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                if (savedJobId != null) {
                    savedJobRepository.deleteById(savedJobId);
                }
                if (captureId != null) {
                    jobCaptureRepository.deleteById(captureId);
                }
                if (postingId != null) {
                    jobPostingRepository.deleteById(postingId);
                }
            });
        } catch (Exception ex) {
            log.error("Failed to rollback capture [postingId={}, captureId={}, savedJobId={}]: {}",
                    postingId, captureId, savedJobId, ex.getMessage());
        }
    }

    private void rollbackManualExtraction(
            Long postingId,
            Long captureId,
            ExtractionStatus prevPostingStatus,
            int prevAttempts,
            String prevError,
            ExtractionStatus prevCaptureStatus
    ) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                jobPostingRepository.findById(postingId).ifPresent(p -> {
                    p.setExtractionStatus(prevPostingStatus);
                    p.setExtractionAttemptCount(prevAttempts);
                    p.setExtractionErrorMessage(prevError);
                    jobPostingRepository.save(p);
                });
                if (captureId != null) {
                    jobCaptureRepository.findById(captureId).ifPresent(c -> {
                        c.setCaptureStatus(prevCaptureStatus);
                        jobCaptureRepository.save(c);
                    });
                }
            });
        } catch (Exception ex) {
            log.error("Failed to rollback manual extraction [postingId={}, captureId={}]: {}",
                    postingId, captureId, ex.getMessage());
        }
    }
}
