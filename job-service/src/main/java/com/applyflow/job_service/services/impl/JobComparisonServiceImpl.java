package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.billing.BillingServiceClient;
import com.applyflow.job_service.dtos.events.JobComparisonCompletedEventDTO;
import com.applyflow.job_service.dtos.events.JobComparisonFailedEventDTO;
import com.applyflow.job_service.dtos.events.JobComparisonRequestedEventDTO;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonRequestedEnvelope;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.ResumeJobComparisonEntity;
import com.applyflow.job_service.enums.ComparisonStatus;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.ResumeJobComparisonRepository;
import com.applyflow.job_service.services.JobComparisonService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobComparisonServiceImpl implements JobComparisonService {

    private final ResumeJobComparisonRepository comparisonRepository;
    private final JobPostingRepository jobPostingRepository;
    private final BillingServiceClient billingServiceClient;

    @Value("${billing-service-enabled}")
    private boolean billingServiceEnabled;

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

        log.info("Completed resume-job comparison [comparisonId={}, userId={}, matchPercentage={}, matchedSkills={}, missingSkills={}]",
                comparison.getId(), comparison.getUserId(), comparison.getMatchPercentage(),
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

        if (billingServiceEnabled && resolvedUserId != null && isNotBlank(reservationKey)) {
            billingServiceClient.releaseOrRefundQuotaSilently(resolvedUserId, reservationKey);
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