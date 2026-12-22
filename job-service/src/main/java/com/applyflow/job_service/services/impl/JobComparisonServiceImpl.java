package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.billing.BillingServiceClient;
import com.applyflow.job_service.dtos.events.JobComparisonCompletedEventDTO;
import com.applyflow.job_service.dtos.events.JobComparisonFailedEventDTO;
import com.applyflow.job_service.dtos.events.JobComparisonRequestedEventDTO;
import com.applyflow.job_service.dtos.events.dependents.ComparisonJobSnapshotDTO;
import com.applyflow.job_service.dtos.events.dependents.ExtractedJobSkillDTO;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonRequestedEnvelope;
import com.applyflow.job_service.dtos.request.JobComparisonRequest;
import com.applyflow.job_service.dtos.response.JobComparisonResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.ResumeJobComparisonEntity;
import com.applyflow.job_service.enums.ComparisonStatus;
import com.applyflow.job_service.exceptions.QuotaExceededException;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.kafka.producer.JobEventPublisher;
import com.applyflow.job_service.mappers.JobQueryMapper;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.ResumeJobComparisonRepository;
import com.applyflow.job_service.services.JobComparisonService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobComparisonServiceImpl implements JobComparisonService {

    private static final String FEATURE_RESUME_COMPARISON = "RESUME_COMPARISON";
    private static final String COMPARISON_KEY_PREFIX = "JOB_CMP:";

    private final ResumeJobComparisonRepository comparisonRepository;
    private final JobPostingRepository jobPostingRepository;
    private final BillingServiceClient billingServiceClient;
    private final JobQueryMapper jobQueryMapper;
    private final JobEventPublisher jobEventPublisher;
    private final TransactionTemplate transactionTemplate;

    @Override
    public JobComparisonResponse requestComparison(Long userId, JobComparisonRequest request) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        if (request == null || request.jobPostingId() == null || request.profileId() == null || request.resumeId() == null) {
            throw new IllegalArgumentException("jobPostingId, profileId, and resumeId are required");
        }

        Optional<ResumeJobComparisonEntity> existingOpt = comparisonRepository
                .findByUserIdAndResumeIdAndJobPostingId(userId, request.resumeId(), request.jobPostingId());

        if (existingOpt.isPresent()) {
            ResumeJobComparisonEntity existing = existingOpt.get();
            if (existing.getStatus() == ComparisonStatus.COMPLETED
                    || existing.getStatus() == ComparisonStatus.PENDING
                    || existing.getStatus() == ComparisonStatus.PROCESSING) {
                return jobQueryMapper.toComparisonResponse(existing);
            }
        }

        JobPostingEntity jobPosting = jobPostingRepository.findByIdWithDetails(request.jobPostingId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Job posting not found with id: " + request.jobPostingId()
                ));

        long nextAttempt = existingOpt.map(c -> c.getAttemptCount() + 1).orElse(1L);
        String quotaKey = COMPARISON_KEY_PREFIX + userId + ":" + request.resumeId()
                + ":" + request.jobPostingId() + ":a" + nextAttempt;

        // NoOpBillingServiceClient auto-approves when billing-service-enabled=false
        BillingServiceClient.QuotaReservationResult quotaResult = billingServiceClient.consumeOrReserveQuota(
                userId,
                FEATURE_RESUME_COMPARISON,
                quotaKey,
                String.valueOf(request.jobPostingId()),
                true
        );
        if (!quotaResult.allowed()) {
            throw new QuotaExceededException(
                    quotaResult.message() != null
                            ? quotaResult.message()
                            : "Insufficient comparison quota or credits"
            );
        }

        record ComparisonTxResult(
                JobComparisonRequestedEventDTO event,
                JobComparisonResponse response
        ) {
        }

        try {
            ComparisonTxResult txResult = transactionTemplate.execute(status -> {
                ResumeJobComparisonEntity entity = existingOpt.orElseGet(ResumeJobComparisonEntity::new);
                entity.setUserId(userId);
                entity.setProfileId(request.profileId());
                entity.setResumeId(request.resumeId());
                entity.setJobPosting(jobPosting);
                entity.setStatus(ComparisonStatus.PENDING);
                entity.setQuotaReservationKey(quotaKey);
                entity.setAttemptCount(nextAttempt);
                entity.setErrorMessage(null);

                ResumeJobComparisonEntity saved = comparisonRepository.save(entity);

                JobComparisonRequestedEventDTO event = JobComparisonRequestedEventDTO.builder()
                        .userId(userId)
                        .comparisonId(saved.getId())
                        .profileId(saved.getProfileId())
                        .resumeId(saved.getResumeId())
                        .jobPostingId(jobPosting.getId())
                        .quotaReservationKey(quotaKey)
                        .attemptNumber(nextAttempt)
                        .jobPosting(buildJobSnapshot(jobPosting))
                        .build();

                return new ComparisonTxResult(event, jobQueryMapper.toComparisonResponse(saved));
            });

            if (txResult == null) {
                throw new IllegalStateException("Failed to persist resume-job comparison request");
            }

            jobEventPublisher.publishJobComparisonRequested(txResult.event());
            return txResult.response();
        } catch (Exception ex) {
            billingServiceClient.releaseOrRefundQuotaSilently(userId, quotaKey);
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public JobComparisonResponse getComparisonById(Long userId, Long comparisonId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        ResumeJobComparisonEntity comparison = comparisonRepository.findByIdAndUserId(comparisonId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Comparison not found with id: " + comparisonId));
        return jobQueryMapper.toComparisonResponse(comparison);
    }

    @Override
    @Transactional(readOnly = true)
    public JobComparisonResponse getComparisonByResumeAndJob(Long userId, Long resumeId, Long jobPostingId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        ResumeJobComparisonEntity comparison = comparisonRepository
                .findByUserIdAndResumeIdAndJobPostingId(userId, resumeId, jobPostingId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Comparison not found for resumeId=" + resumeId + " and jobPostingId=" + jobPostingId
                ));
        return jobQueryMapper.toComparisonResponse(comparison);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<JobComparisonResponse> getUserComparisons(Long userId, Pageable pageable) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        return jobQueryMapper.toPagedComparisonResponse(
                comparisonRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
        );
    }

    private ComparisonJobSnapshotDTO buildJobSnapshot(JobPostingEntity jobPosting) {
        List<ExtractedJobSkillDTO> skillSnapshots = jobPosting.getJobPostingSkills() == null
                ? List.of()
                : jobPosting.getJobPostingSkills().stream()
                .filter(jps -> jps.getSkill() != null)
                .map(jps -> ExtractedJobSkillDTO.builder()
                        .name(jps.getSkill().getName())
                        .slug(jps.getSkill().getSlug())
                        .skillType(jps.getSkillType())
                        .skillImportance(jps.getSkillImportance())
                        .build())
                .toList();

        return ComparisonJobSnapshotDTO.builder()
                .title(jobPosting.getTitle())
                .companyName(jobPosting.getCompany() != null ? jobPosting.getCompany().getName() : null)
                .workMode(jobPosting.getWorkMode())
                .employmentType(jobPosting.getEmploymentType())
                .experienceMin(jobPosting.getExperienceMin())
                .experienceMax(jobPosting.getExperienceMax())
                .description(jobPosting.getDescription())
                .skills(skillSnapshots)
                .build();
    }

    @Override
    @Transactional
    public void processComparisonRequested(JobComparisonRequestedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid job comparison requested event payload on topic: " + topic);
        }

        JobComparisonRequestedEventDTO event = envelope.getData();
        Optional<ResumeJobComparisonEntity> existingOpt = resolveComparison(
                event.getComparisonId(),
                event.getUserId(),
                event.getResumeId(),
                event.getJobPostingId()
        );

        ResumeJobComparisonEntity comparison;
        if (existingOpt.isPresent()) {
            comparison = existingOpt.get();
            if (isTerminalStatus(comparison.getStatus())) {
                log.info("Ignoring comparison requested event for terminal comparison [eventId={}, comparisonId={}, status={}]",
                        envelope.getEventId(), comparison.getId(), comparison.getStatus());
                return;
            }
        } else {
            if (event.getUserId() == null
                    || event.getProfileId() == null
                    || event.getResumeId() == null
                    || event.getJobPostingId() == null) {
                throw new IllegalArgumentException(
                        "Cannot initialize missing comparison without userId, profileId, resumeId, and jobPostingId"
                );
            }

            JobPostingEntity jobPosting = jobPostingRepository.findById(event.getJobPostingId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Job posting not found with id: " + event.getJobPostingId()
                    ));

            comparison = new ResumeJobComparisonEntity();
            comparison.setUserId(event.getUserId());
            comparison.setProfileId(event.getProfileId());
            comparison.setResumeId(event.getResumeId());
            comparison.setJobPosting(jobPosting);
        }

        comparison.setStatus(ComparisonStatus.PROCESSING);
        if (event.getAttemptNumber() != null && event.getAttemptNumber() > 0) {
            comparison.setAttemptCount(event.getAttemptNumber());
        }
        if (isNotBlank(event.getQuotaReservationKey())) {
            comparison.setQuotaReservationKey(event.getQuotaReservationKey().trim());
        }
        comparison.setErrorMessage(null);

        ResumeJobComparisonEntity saved = comparisonRepository.save(comparison);
        log.info("Marked resume-job comparison as PROCESSING [comparisonId={}, userId={}, resumeId={}, jobPostingId={}]",
                saved.getId(), saved.getUserId(), saved.getResumeId(),
                saved.getJobPosting() != null ? saved.getJobPosting().getId() : null);
    }

    @Override
    @Transactional
    public void processComparisonResult(JobComparisonCompletedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid job comparison completed event payload on topic: " + topic);
        }

        JobComparisonCompletedEventDTO event = envelope.getData();
        ResumeJobComparisonEntity comparison = resolveComparison(
                event.getComparisonId(),
                event.getUserId(),
                event.getResumeId(),
                event.getJobPostingId()
        ).orElseThrow(() -> new ResourceNotFoundException(
                "Resume-job comparison not found [comparisonId=" + event.getComparisonId()
                        + ", userId=" + event.getUserId()
                        + ", resumeId=" + event.getResumeId()
                        + ", jobPostingId=" + event.getJobPostingId() + "]"
        ));

        if (comparison.getStatus() == ComparisonStatus.COMPLETED) {
            log.info("Resume-job comparison is already COMPLETED; skipping duplicate result [eventId={}, comparisonId={}]",
                    envelope.getEventId(), comparison.getId());
            return;
        }

        comparison.setStatus(ComparisonStatus.COMPLETED);
        comparison.setMatchPercentage(event.getMatchPercentage());
        comparison.setMatchSkillCount(event.getMatchSkillCount());
        comparison.setMissingSkillCount(event.getMissingSkillCount());
        comparison.setComparisonReport(buildComparisonReportPayload(event));
        comparison.setErrorMessage(null);

        if (isNotBlank(event.getQuotaReservationKey())) {
            comparison.setQuotaReservationKey(event.getQuotaReservationKey().trim());
        }

        comparisonRepository.save(comparison);

        Long resolvedUserId = event.getUserId() != null ? event.getUserId() : comparison.getUserId();
        String reservationKey = isNotBlank(event.getQuotaReservationKey())
                ? event.getQuotaReservationKey().trim()
                : comparison.getQuotaReservationKey();
        Long comparisonId = comparison.getId();

        if (resolvedUserId != null && isNotBlank(reservationKey)) {
            runAfterCommit(() -> billingServiceClient.captureQuotaSilently(resolvedUserId, reservationKey, comparisonId));
        }

        log.info("Completed resume-job comparison [comparisonId={}, userId={}, matchPercentage={}, matchedSkills={}, missingSkills={}]",
                comparisonId, resolvedUserId, comparison.getMatchPercentage(),
                comparison.getMatchSkillCount(), comparison.getMissingSkillCount());
    }

    @Override
    @Transactional
    public void processComparisonFailure(JobComparisonFailedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid job comparison failed event payload on topic: " + topic);
        }

        JobComparisonFailedEventDTO event = envelope.getData();
        ResumeJobComparisonEntity comparison = resolveComparison(
                event.getComparisonId(),
                event.getUserId(),
                event.getResumeId(),
                event.getJobPostingId()
        ).orElseThrow(() -> new ResourceNotFoundException(
                "Resume-job comparison not found [comparisonId=" + event.getComparisonId()
                        + ", userId=" + event.getUserId()
                        + ", resumeId=" + event.getResumeId()
                        + ", jobPostingId=" + event.getJobPostingId() + "]"
        ));

        if (isTerminalStatus(comparison.getStatus())) {
            log.info("Ignoring comparison failed event for comparison in terminal state [eventId={}, comparisonId={}, status={}]",
                    envelope.getEventId(), comparison.getId(), comparison.getStatus());
            return;
        }

        if (event.getAttemptNumber() != null && event.getAttemptNumber() > 0) {
            comparison.setAttemptCount(event.getAttemptNumber());
        }

        String formattedError = formatErrorMessage(event.getErrorCode(), event.getErrorMessage());
        comparison.setErrorMessage(formattedError);

        if (Boolean.TRUE.equals(event.getRetryable())) {
            comparison.setStatus(ComparisonStatus.PROCESSING);
            comparisonRepository.save(comparison);

            log.warn("Retryable job comparison failure [comparisonId={}, attempt={}, error={}]; awaiting retry",
                    comparison.getId(), comparison.getAttemptCount(), formattedError);
            return;
        }

        comparison.setStatus(ComparisonStatus.FAILED);
        comparisonRepository.save(comparison);

        Long resolvedUserId = event.getUserId() != null ? event.getUserId() : comparison.getUserId();
        String reservationKey = isNotBlank(event.getQuotaReservationKey())
                ? event.getQuotaReservationKey().trim()
                : comparison.getQuotaReservationKey();

        if (resolvedUserId != null && isNotBlank(reservationKey)) {
            runAfterCommit(() -> billingServiceClient.releaseOrRefundQuotaSilently(resolvedUserId, reservationKey));
        }

        log.error("Terminal job comparison failure [comparisonId={}, userId={}, reservationKey={}, error={}]",
                comparison.getId(), resolvedUserId, reservationKey, formattedError);
    }

    private Optional<ResumeJobComparisonEntity> resolveComparison(
            Long comparisonId,
            Long userId,
            Long resumeId,
            Long jobPostingId
    ) {
        if (comparisonId != null) {
            Optional<ResumeJobComparisonEntity> byId = (userId != null)
                    ? comparisonRepository.findByIdAndUserId(comparisonId, userId)
                    : comparisonRepository.findById(comparisonId);
            if (byId.isPresent()) {
                return byId;
            }
        }

        if (userId != null && resumeId != null && jobPostingId != null) {
            return comparisonRepository.findByUserIdAndResumeIdAndJobPostingId(userId, resumeId, jobPostingId);
        }

        return Optional.empty();
    }

    private Map<String, Object> buildComparisonReportPayload(JobComparisonCompletedEventDTO event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (event.getComparisonReport() != null && !event.getComparisonReport().isEmpty()) {
            payload.putAll(event.getComparisonReport());
        }

        if (isNotBlank(event.getProvider())) {
            payload.putIfAbsent("provider", event.getProvider());
        }
        if (isNotBlank(event.getModelName())) {
            payload.putIfAbsent("modelName", event.getModelName());
        }
        if (isNotBlank(event.getPromptVersion())) {
            payload.putIfAbsent("promptVersion", event.getPromptVersion());
        }
        if (event.getUsage() != null) {
            payload.putIfAbsent("usage", event.getUsage());
        }
        return payload;
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private boolean isTerminalStatus(ComparisonStatus status) {
        return status == ComparisonStatus.COMPLETED || status == ComparisonStatus.FAILED;
    }

    private String formatErrorMessage(String errorCode, String errorMessage) {
        String message = Objects.toString(errorMessage, "Resume-job comparison failed");
        if (isNotBlank(errorCode)) {
            return "[" + errorCode.trim() + "] " + message;
        }
        return message;
    }

    private boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}