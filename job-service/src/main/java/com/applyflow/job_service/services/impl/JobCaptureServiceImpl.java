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
import com.applyflow.job_service.services.JobCaptureService;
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
public class JobCaptureServiceImpl implements JobCaptureService {

    private static final String FEATURE_JOB_EXTRACTION = "JOB_EXTRACTION";
    private static final String EXTRACTION_KEY_PREFIX = "JOB_EXT:";
    private static final int SHORT_HASH_LENGTH = 24;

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

        // 1. Duplicate check (idempotencyKey -> urlHash -> contentHash) before reserving credits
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

        // 2. Reserve extraction credits using a compact key (< 100 chars)
        boolean allowPaidCredits = !isExtensionTriggered(rawIdempotencyKey);
        String shortHash = urlHash.substring(0, Math.min(SHORT_HASH_LENGTH, urlHash.length()));
        String quotaKey = EXTRACTION_KEY_PREFIX + authenticatedUserId + ":" + shortHash + ":a1";

        QuotaReservationResult quotaResult = billingServiceClient.consumeOrReserveQuota(
                authenticatedUserId,
                FEATURE_JOB_EXTRACTION,
                quotaKey,
                urlHash,
                allowPaidCredits
        );

        // 3. Handle denied reservation
        if (!quotaResult.allowed()) {
            if (allowPaidCredits) {
                throw new QuotaExceededException(
                        quotaResult.message() != null
                                ? quotaResult.message()
                                : "Insufficient credits for job extraction"
                );
            }
            return persistWaitingForCredits(
                    request, authenticatedUserId, canonicalUrl, urlHash, contentHash,
                    sourceDomain, rawTextHash, resolvedIdempotencyKey, shouldSaveJob
            );
        }

        // 4. Save new job posting + capture + saved job in DB (release credit if DB save fails)
        CaptureTxResult txResult;
        try {
            txResult = transactionTemplate.execute(status -> {
                // Keep mapper call unchanged; set quotaReservationKey directly on entity
                JobPostingEntity newPosting = jobCaptureMapper.toPendingJobPostingEntity(
                        request, canonicalUrl, urlHash, contentHash,
                        sourceDomain, null, ExtractionStatus.PENDING
                );
                newPosting.setQuotaReservationKey(quotaKey);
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
        } catch (Exception dbEx) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw dbEx;
        }

        if (txResult == null) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw new IllegalStateException("Failed to save job capture");
        }

        // 5. Publish Kafka event outside DB transaction; release credit + rollback DB rows on publish failure
        try {
            jobEventPublisher.publishJobExtractionRequested(txResult.event());
        } catch (Exception ex) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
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

        record ManualPreflight(
                boolean skip,
                JobExtractionStatusResponse existingResponse,
                int nextAttempt
        ) {}

        // 1. Verify ownership and status before reserving credits
        ManualPreflight preflight = transactionTemplate.execute(status -> {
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
                return new ManualPreflight(true, jobQueryMapper.toExtractionStatusResponse(posting), 0);
            }

            int currentAttempts = Optional.ofNullable(posting.getExtractionAttemptCount()).orElse(0);
            return new ManualPreflight(false, null, currentAttempts + 1);
        });

        if (preflight == null) {
            throw new IllegalStateException("Failed to inspect job posting for extraction: " + jobPostingId);
        }
        if (preflight.skip()) {
            return preflight.existingResponse();
        }

        // 2. Reserve extraction credits
        String quotaKey = EXTRACTION_KEY_PREFIX + authenticatedUserId + ":" + jobPostingId + ":a" + preflight.nextAttempt();
        QuotaReservationResult quotaResult = billingServiceClient.consumeOrReserveQuota(
                authenticatedUserId,
                FEATURE_JOB_EXTRACTION,
                quotaKey,
                String.valueOf(jobPostingId),
                true
        );

        if (!quotaResult.allowed()) {
            throw new QuotaExceededException(
                    quotaResult.message() != null
                            ? quotaResult.message()
                            : "Insufficient extraction quota or credits to trigger AI extraction"
            );
        }

        record ManualTxResult(
                boolean skippedDueToRace,
                JobExtractionRequestedEventDTO event,
                JobExtractionStatusResponse response,
                Long captureId,
                ExtractionStatus prevPostingStatus,
                int prevAttempts,
                String prevError,
                String prevQuotaKey,
                ExtractionStatus prevCaptureStatus
        ) {}

        ManualTxResult result;
        try {
            result = transactionTemplate.execute(status -> {
                JobPostingEntity posting = jobPostingRepository.findById(jobPostingId)
                        .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

                if (isCompletedOrInFlight(posting.getExtractionStatus())) {
                    return new ManualTxResult(
                            true, null, jobQueryMapper.toExtractionStatusResponse(posting),
                            null, null, 0, null, null, null
                    );
                }

                ExtractionStatus prevPostingStatus = posting.getExtractionStatus();
                int prevAttempts = Optional.ofNullable(posting.getExtractionAttemptCount()).orElse(0);
                String prevError = posting.getExtractionErrorMessage();
                String prevQuotaKey = posting.getQuotaReservationKey();

                posting.setExtractionStatus(ExtractionStatus.PENDING);
                posting.setExtractionAttemptCount(preflight.nextAttempt());
                posting.setQuotaReservationKey(quotaKey);
                posting.setExtractionErrorMessage(null);
                posting = jobPostingRepository.save(posting);

                JobCaptureEntity capture = jobCaptureRepository
                        .findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Job capture not found for posting id: " + jobPostingId
                        ));

                ExtractionStatus prevCaptureStatus = capture.getCaptureStatus();
                capture.setCaptureStatus(ExtractionStatus.PENDING);
                capture = jobCaptureRepository.save(capture);

                return new ManualTxResult(
                        false,
                        jobCaptureMapper.toExtractionRequestedEvent(capture, posting),
                        jobQueryMapper.toExtractionStatusResponse(posting),
                        capture.getId(),
                        prevPostingStatus,
                        prevAttempts,
                        prevError,
                        prevQuotaKey,
                        prevCaptureStatus
                );
            });
        } catch (Exception ex) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw ex;
        }

        if (result == null) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            throw new IllegalStateException("Failed to trigger extraction for jobPostingId: " + jobPostingId);
        }
        if (result.skippedDueToRace()) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            return result.response();
        }

        try {
            jobEventPublisher.publishJobExtractionRequested(result.event());
        } catch (Exception ex) {
            billingServiceClient.releaseOrRefundQuotaSilently(authenticatedUserId, quotaKey);
            rollbackManualExtraction(
                    jobPostingId,
                    result.captureId(),
                    result.prevPostingStatus(),
                    result.prevAttempts(),
                    result.prevError(),
                    result.prevQuotaKey(),
                    result.prevCaptureStatus()
            );
            throw ex;
        }

        return result.response();
    }

    private JobCaptureResponse persistWaitingForCredits(
            JobCaptureRequest request,
            Long authenticatedUserId,
            String canonicalUrl,
            String urlHash,
            String contentHash,
            String sourceDomain,
            String rawTextHash,
            String resolvedIdempotencyKey,
            boolean shouldSaveJob
    ) {
        return transactionTemplate.execute(status -> {
            JobPostingEntity waitingPosting = jobCaptureMapper.toPendingJobPostingEntity(
                    request, canonicalUrl, urlHash, contentHash,
                    sourceDomain, null, ExtractionStatus.WAITING_FOR_CREDITS
            );
            waitingPosting.setExtractionAttemptCount(0);
            waitingPosting = jobPostingRepository.save(waitingPosting);

            JobCaptureEntity newCapture = jobCaptureRepository.save(
                    jobCaptureMapper.toJobCaptureEntity(
                            request, authenticatedUserId, waitingPosting,
                            rawTextHash, resolvedIdempotencyKey, ExtractionStatus.WAITING_FOR_CREDITS
                    )
            );

            Long savedJobId = null;
            if (shouldSaveJob) {
                savedJobId = savedJobRepository.save(
                        jobCaptureMapper.toSavedJobEntity(
                                authenticatedUserId, waitingPosting, newCapture.getId(), SavedJobStatus.SAVED
                        )
                ).getId();
            }

            return jobCaptureMapper.toCaptureResponse(newCapture, waitingPosting, savedJobId, false);
        });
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

        int attempts = Optional.of(existingPosting.getExtractionAttemptCount()).orElse(0);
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

    private boolean isExtensionTriggered(String rawIdempotencyKey) {
        if (rawIdempotencyKey == null || rawIdempotencyKey.isBlank()) {
            return true;
        }
        String normalizedKey = rawIdempotencyKey.trim().toLowerCase(Locale.ROOT);
        return !normalizedKey.startsWith("manual") && !normalizedKey.startsWith("web");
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
            String prevQuotaKey,
            ExtractionStatus prevCaptureStatus
    ) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                jobPostingRepository.findById(postingId).ifPresent(p -> {
                    p.setExtractionStatus(prevPostingStatus);
                    p.setExtractionAttemptCount(prevAttempts);
                    p.setExtractionErrorMessage(prevError);
                    p.setQuotaReservationKey(prevQuotaKey);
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