package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.billing.BillingServiceClient;
import com.applyflow.job_service.billing.BillingServiceClient.QuotaReservationResult;
import com.applyflow.job_service.dtos.events.JobExtractionRequestedEventDTO;
import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import com.applyflow.job_service.dtos.response.JobCaptureResponse;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.entities.JobCaptureEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.exceptions.QuotaExceededException;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.kafka.producer.JobEventPublisher;
import com.applyflow.job_service.mappers.JobCaptureMapper;
import com.applyflow.job_service.mappers.JobQueryMapper;
import com.applyflow.job_service.repositories.JobCaptureRepository;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.SavedJobRepository;
import com.applyflow.job_service.utils.JobCaptureNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Locale;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobCaptureServiceImpl implements com.applyflow.job_service.services.JobCaptureService {

    private static final String FEATURE_JOB_EXTRACTION = "JOB_EXTRACTION";

    private final JobCaptureRepository jobCaptureRepository;
    private final JobPostingRepository jobPostingRepository;
    private final SavedJobRepository savedJobRepository;
    private final JobCaptureMapper jobCaptureMapper;
    private final JobQueryMapper jobQueryMapper;
    private final JobCaptureNormalizer normalizer;
    private final JobEventPublisher jobEventPublisher;
    private final BillingServiceClient billingServiceClient;
    private final TransactionTemplate transactionTemplate;

    private record CaptureTxResult(
            JobCaptureResponse response,
            JobExtractionRequestedEventDTO extractionRequestedEvent,
            Long newJobPostingId,
            Long newJobCaptureId,
            Long newSavedJobId
    ) {
    }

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
                rawIdempotencyKey,
                authenticatedUserId,
                urlHash
        );

        // 1. Request-level idempotency check before charging quota/credits
        Optional<JobCaptureEntity> existingByKey = jobCaptureRepository.findByIdempotencyKey(resolvedIdempotencyKey);
        if (existingByKey.isPresent()) {
            JobCaptureEntity existingCapture = existingByKey.get();
            JobPostingEntity existingPosting = existingCapture.getJobPosting();
            Long existingSavedJobId = existingPosting != null
                    ? savedJobRepository.findByUserIdAndJobPostingId(authenticatedUserId, existingPosting.getId())
                    .map(SavedJobEntity::getId)
                    .orElse(null)
                    : null;

            return jobCaptureMapper.toCaptureResponse(
                    existingCapture,
                    existingPosting,
                    existingSavedJobId,
                    true
            );
        }

        String contentHash = normalizer.computeContentHash(request.rawText());
        String rawTextHash = normalizer.computeRawTextHash(request.rawText());
        String sourceDomain = normalizer.extractSourceDomain(canonicalUrl);
        boolean shouldSaveJob = request.saveJob() == null || request.saveJob();

        // 2. Deduplicate against existing canonical URL or content hash before consuming quota
        JobCaptureResponse duplicateResponse = transactionTemplate.execute(status -> {
            Optional<JobPostingEntity> duplicatePostingOpt = jobPostingRepository.findByUrlHash(urlHash);
            if (duplicatePostingOpt.isEmpty()) {
                duplicatePostingOpt = jobPostingRepository.findFirstByContentHashOrderByCreatedAtAsc(contentHash);
            }
            if (duplicatePostingOpt.isEmpty()) {
                return null;
            }

            JobPostingEntity existingPosting = duplicatePostingOpt.get();
            ExtractionStatus postingStatus = existingPosting.getExtractionStatus() != null
                    ? existingPosting.getExtractionStatus()
                    : ExtractionStatus.PENDING;

            JobCaptureEntity capture = jobCaptureRepository.save(
                    jobCaptureMapper.toJobCaptureEntity(
                            request,
                            authenticatedUserId,
                            existingPosting,
                            rawTextHash,
                            resolvedIdempotencyKey,
                            postingStatus
                    )
            );

            Long savedJobId = null;
            Optional<SavedJobEntity> existingSavedOpt = savedJobRepository
                    .findByUserIdAndJobPostingId(authenticatedUserId, existingPosting.getId());

            if (existingSavedOpt.isPresent()) {
                savedJobId = existingSavedOpt.get().getId();
            } else if (shouldSaveJob) {
                SavedJobEntity newlySaved = savedJobRepository.save(
                        jobCaptureMapper.toSavedJobEntity(
                                authenticatedUserId,
                                existingPosting,
                                capture.getId(),
                                SavedJobStatus.SAVED
                        )
                );
                savedJobId = newlySaved.getId();
            }

            return jobCaptureMapper.toCaptureResponse(capture, existingPosting, savedJobId, true);
        });

        if (duplicateResponse != null) {
            return duplicateResponse;
        }

        // 3. New job posting: check free quota first; never auto-spend paid credits on extension captures
        boolean allowPaidCredits = !isExtensionTriggered(request);
        String quotaKey = FEATURE_JOB_EXTRACTION + ":" + authenticatedUserId + ":" + urlHash + ":attempt-1";

        QuotaReservationResult quotaResult = billingServiceClient.consumeOrReserveQuota(
                authenticatedUserId,
                FEATURE_JOB_EXTRACTION,
                quotaKey,
                urlHash,
                allowPaidCredits
        );

        // 4. Extension capture with exhausted free quota -> save as WAITING_FOR_CREDITS without AI extraction
        if (!quotaResult.allowed()) {
            return transactionTemplate.execute(status -> {
                JobPostingEntity waitingPosting = jobCaptureMapper.toPendingJobPostingEntity(
                        request,
                        canonicalUrl,
                        urlHash,
                        contentHash,
                        sourceDomain,
                        null,
                        ExtractionStatus.WAITING_FOR_CREDITS
                );
                waitingPosting.setExtractionAttemptCount(0);
                waitingPosting = jobPostingRepository.save(waitingPosting);

                JobCaptureEntity newCapture = jobCaptureRepository.save(
                        jobCaptureMapper.toJobCaptureEntity(
                                request,
                                authenticatedUserId,
                                waitingPosting,
                                rawTextHash,
                                resolvedIdempotencyKey,
                                ExtractionStatus.WAITING_FOR_CREDITS
                        )
                );

                Long savedJobId = null;
                if (shouldSaveJob) {
                    SavedJobEntity savedJob = savedJobRepository.save(
                            jobCaptureMapper.toSavedJobEntity(
                                    authenticatedUserId,
                                    waitingPosting,
                                    newCapture.getId(),
                                    SavedJobStatus.SAVED
                            )
                    );
                    savedJobId = savedJob.getId();
                }

                return jobCaptureMapper.toCaptureResponse(newCapture, waitingPosting, savedJobId, false);
            });
        }

        // 5. Quota/credits reserved -> persist PENDING job posting and publish ai.job.extraction.requested
        CaptureTxResult txResult;
        try {
            txResult = transactionTemplate.execute(status -> {
                JobPostingEntity newPosting = jobCaptureMapper.toPendingJobPostingEntity(
                        request,
                        canonicalUrl,
                        urlHash,
                        contentHash,
                        sourceDomain,
                        quotaKey,
                        ExtractionStatus.PENDING
                );
                newPosting = jobPostingRepository.save(newPosting);

                JobCaptureEntity newCapture = jobCaptureRepository.save(
                        jobCaptureMapper.toJobCaptureEntity(
                                request,
                                authenticatedUserId,
                                newPosting,
                                rawTextHash,
                                resolvedIdempotencyKey,
                                ExtractionStatus.PENDING
                        )
                );

                Long savedJobId = null;
                if (shouldSaveJob) {
                    SavedJobEntity savedJob = savedJobRepository.save(
                            jobCaptureMapper.toSavedJobEntity(
                                    authenticatedUserId,
                                    newPosting,
                                    newCapture.getId(),
                                    SavedJobStatus.SAVED
                            )
                    );
                    savedJobId = savedJob.getId();
                }

                JobCaptureResponse response = jobCaptureMapper.toCaptureResponse(
                        newCapture,
                        newPosting,
                        savedJobId,
                        false
                );
                JobExtractionRequestedEventDTO extractionEvent = jobCaptureMapper.toExtractionRequestedEvent(
                        newCapture,
                        newPosting
                );

                return new CaptureTxResult(
                        response,
                        extractionEvent,
                        newPosting.getId(),
                        newCapture.getId(),
                        savedJobId
                );
            });
        } catch (Exception dbEx) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw dbEx;
        }

        if (txResult == null) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw new IllegalStateException("Failed to persist job capture transaction");
        }

        if (txResult.extractionRequestedEvent() != null) {
            try {
                jobEventPublisher.publishJobExtractionRequested(txResult.extractionRequestedEvent());
            } catch (Exception publishEx) {
                billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
                compensateFailedNewCapture(
                        txResult.newSavedJobId(),
                        txResult.newJobCaptureId(),
                        txResult.newJobPostingId()
                );
                throw publishEx;
            }
        }

        return txResult.response();
    }

    @Override
    public JobExtractionStatusResponse triggerManualExtraction(Long authenticatedUserId, Long jobPostingId) {
        if (authenticatedUserId == null || authenticatedUserId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        if (jobPostingId == null || jobPostingId <= 0) {
            throw new IllegalArgumentException("Valid jobPostingId is required");
        }

        JobPostingEntity posting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

        // Return immediately without charging if extraction is already completed or in-flight
        if (posting.getExtractionStatus() == ExtractionStatus.COMPLETED
                || posting.getExtractionStatus() == ExtractionStatus.PENDING
                || posting.getExtractionStatus() == ExtractionStatus.PROCESSING) {
            return jobQueryMapper.toExtractionStatusResponse(posting);
        }

        int nextAttempt = posting.getExtractionAttemptCount() + 1;
        String quotaKey = FEATURE_JOB_EXTRACTION + ":" + authenticatedUserId + ":" + posting.getId() + ":attempt-" + nextAttempt;

        QuotaReservationResult quotaResult = billingServiceClient.consumeOrReserveQuota(
                authenticatedUserId,
                FEATURE_JOB_EXTRACTION,
                quotaKey,
                String.valueOf(posting.getId()),
                true
        );

        if (!quotaResult.allowed()) {
            throw new QuotaExceededException(
                    quotaResult.message() != null
                            ? quotaResult.message()
                            : "Insufficient extraction quota or credits to trigger AI extraction"
            );
        }

        record ManualTriggerTxResult(
                JobExtractionRequestedEventDTO event,
                JobExtractionStatusResponse statusResponse
        ) {
        }

        try {
            ManualTriggerTxResult result = transactionTemplate.execute(status -> {
                JobPostingEntity managedPosting = jobPostingRepository.findById(jobPostingId)
                        .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

                managedPosting.setExtractionStatus(ExtractionStatus.PENDING);
                managedPosting.setQuotaReservationKey(quotaKey);
                managedPosting.setExtractionAttemptCount(nextAttempt);
                managedPosting.setExtractionErrorMessage(null);
                managedPosting = jobPostingRepository.save(managedPosting);

                JobCaptureEntity capture = jobCaptureRepository
                        .findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Job capture not found for posting id: " + jobPostingId
                        ));
                capture.setCaptureStatus(ExtractionStatus.PENDING);
                capture = jobCaptureRepository.save(capture);

                JobExtractionRequestedEventDTO event = jobCaptureMapper.toExtractionRequestedEvent(
                        capture,
                        managedPosting
                );
                JobExtractionStatusResponse statusResponse = jobQueryMapper.toExtractionStatusResponse(managedPosting);

                return new ManualTriggerTxResult(event, statusResponse);
            });

            if (result != null && result.event() != null) {
                jobEventPublisher.publishJobExtractionRequested(result.event());
                return result.statusResponse();
            }

            throw new IllegalStateException("Failed to prepare manual extraction event for jobPostingId: " + jobPostingId);
        } catch (Exception ex) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw ex;
        }
    }

    @Override
    public boolean isExtensionTriggered(JobCaptureRequest request) {
        if (request == null || request.idempotencyKey() == null || request.idempotencyKey().isBlank()) {
            return true;
        }
        String normalizedKey = request.idempotencyKey().trim().toLowerCase(Locale.ROOT);
        return !normalizedKey.startsWith("manual") && !normalizedKey.startsWith("web");
    }

    @Override
    public void compensateFailedNewCapture(Long savedJobId, Long jobCaptureId, Long jobPostingId) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                if (savedJobId != null) {
                    savedJobRepository.deleteById(savedJobId);
                }
                if (jobCaptureId != null) {
                    jobCaptureRepository.deleteById(jobCaptureId);
                }
                if (jobPostingId != null) {
                    jobPostingRepository.deleteById(jobPostingId);
                }
            });
        } catch (Exception ex) {
            log.error("Failed to rollback captured job records [jobPostingId={}, jobCaptureId={}, savedJobId={}]: {}",
                    jobPostingId, jobCaptureId, savedJobId, ex.getMessage());
        }
    }
}