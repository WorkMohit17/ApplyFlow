package com.applyflow.job_service.mappers;

import com.applyflow.job_service.dtos.events.JobExtractionRequestedEventDTO;
import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import com.applyflow.job_service.dtos.response.JobCaptureResponse;
import com.applyflow.job_service.entities.JobCaptureEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.SavedJobStatus;
import org.springframework.stereotype.Component;

@Component
public class JobCaptureMapper {

    private static final String DEFAULT_UNTITLED_JOB = "Untitled Job Posting";

    public JobPostingEntity toPendingJobPostingEntity(
            JobCaptureRequest request,
            String canonicalUrl,
            String urlHash,
            String contentHash,
            String sourceDomain,
            String quotaReservationKey,
            ExtractionStatus initialStatus
    ) {
        String resolvedTitle = (request.pageTitle() != null && !request.pageTitle().isBlank())
                ? request.pageTitle().trim()
                : DEFAULT_UNTITLED_JOB;

        JobPostingEntity posting = new JobPostingEntity();
        posting.setCanonicalUrl(canonicalUrl);
        posting.setUrlHash(urlHash);
        posting.setContentHash(contentHash);
        posting.setTitle(resolvedTitle);
        posting.setDescription(request.rawText());
        posting.setSourceDomain(sourceDomain);
        posting.setQuotaReservationKey(quotaReservationKey);
        posting.setExtractionAttemptCount(1);
        posting.setExtractionStatus(initialStatus);
        return posting;
    }

    public JobCaptureEntity toJobCaptureEntity(
            JobCaptureRequest request,
            Long userId,
            JobPostingEntity jobPosting,
            String rawTextHash,
            String idempotencyKey,
            ExtractionStatus captureStatus
    ) {
        JobCaptureEntity capture = new JobCaptureEntity();
        capture.setUserId(userId);
        capture.setJobPosting(jobPosting);
        capture.setPageUrl(request.pageUrl().trim());
        capture.setPageTitle(request.pageTitle() != null ? request.pageTitle().trim() : null);
        capture.setRawText(request.rawText());
        capture.setRawTextHash(rawTextHash);
        capture.setIdempotencyKey(idempotencyKey);
        capture.setCaptureStatus(captureStatus);
        return capture;
    }

    public SavedJobEntity toSavedJobEntity(
            Long userId,
            JobPostingEntity jobPosting,
            Long captureId,
            SavedJobStatus savedJobStatus
    ) {
        SavedJobEntity savedJob = new SavedJobEntity();
        savedJob.setUserId(userId);
        savedJob.setJobPosting(jobPosting);
        savedJob.setCaptureId(captureId);
        savedJob.setSavedJobStatus(savedJobStatus);
        return savedJob;
    }

    public JobExtractionRequestedEventDTO toExtractionRequestedEvent(
            JobCaptureEntity capture,
            JobPostingEntity posting
    ) {
        return JobExtractionRequestedEventDTO.builder()
                .userId(capture.getUserId())
                .captureId(capture.getId())
                .jobPostingId(posting.getId())
                .pageUrl(capture.getPageUrl())
                .canonicalUrl(posting.getCanonicalUrl())
                .urlHash(posting.getUrlHash())
                .rawText(capture.getRawText())
                .rawTextHash(capture.getRawTextHash())
                .sourceDomain(posting.getSourceDomain())
                .quotaReservationKey(posting.getQuotaReservationKey())
                .attemptNumber(posting.getExtractionAttemptCount())
                .build();
    }

    public JobCaptureResponse toCaptureResponse(
            JobCaptureEntity capture,
            JobPostingEntity posting,
            Long savedJobId,
            boolean deduplicated
    ) {
        Long jobPostingId = posting != null ? posting.getId() : null;

        return new JobCaptureResponse(
                capture.getId(),
                jobPostingId,
                savedJobId,
                capture.getPageUrl(),
                capture.getPageTitle(),
                capture.getCaptureStatus(),
                deduplicated,
                capture.getCapturedAt()
        );
    }
}