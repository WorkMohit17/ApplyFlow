package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.analytics.AnalyticsServiceClient;
import com.applyflow.job_service.dtos.request.SaveJobRequest;
import com.applyflow.job_service.dtos.request.UpdateSavedJobStatusRequest;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.dtos.response.JobPostingDetailResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.dtos.response.SavedJobSummaryResponse;
import com.applyflow.job_service.entities.JobCaptureEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.enums.WorkMode;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.mappers.JobCaptureMapper;
import com.applyflow.job_service.mappers.JobQueryMapper;
import com.applyflow.job_service.repositories.JobCaptureRepository;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.SavedJobRepository;
import com.applyflow.job_service.services.JobQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobQueryServiceImpl implements JobQueryService {

    private final JobPostingRepository jobPostingRepository;
    private final JobCaptureRepository jobCaptureRepository;
    private final SavedJobRepository savedJobRepository;
    private final JobQueryMapper jobQueryMapper;
    private final JobCaptureMapper jobCaptureMapper;
    private final TransactionTemplate transactionTemplate;
    private final AnalyticsServiceClient analyticsServiceClient;

    @Override
    @Transactional(readOnly = true)
    public JobPostingDetailResponse getJobPostingDetails(Long userId, Long jobPostingId) {
        validateUserId(userId);
        validateId(jobPostingId, "jobPostingId");

        JobPostingEntity posting = jobPostingRepository.findByIdWithDetails(jobPostingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

        ensureUserHasAccess(userId, jobPostingId);

        return jobQueryMapper.toDetailResponse(posting);
    }

    @Override
    @Transactional(readOnly = true)
    public JobExtractionStatusResponse getExtractionStatus(Long userId, Long jobPostingId) {
        validateUserId(userId);
        validateId(jobPostingId, "jobPostingId");

        JobPostingEntity posting = jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

        ensureUserHasAccess(userId, jobPostingId);

        return jobQueryMapper.toExtractionStatusResponse(posting);
    }

    @Override
    public SavedJobSummaryResponse saveJob(Long userId, SaveJobRequest request) {
        validateUserId(userId);
        if (request == null || request.jobPostingId() == null || request.jobPostingId() <= 0) {
            throw new IllegalArgumentException("Valid jobPostingId is required");
        }

        Long jobPostingId = request.jobPostingId();

        try {
            SavedJobSummaryResponse response = transactionTemplate.execute(status -> {
                // Idempotent check: return existing saved job if user already bookmarked this posting
                Optional<SavedJobEntity> existingOpt = savedJobRepository
                        .findByUserIdAndJobPostingId(userId, jobPostingId);
                if (existingOpt.isPresent()) {
                    return jobQueryMapper.toSavedJobSummaryResponse(existingOpt.get());
                }

                JobPostingEntity posting = jobPostingRepository.findById(jobPostingId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Job posting not found with id: " + jobPostingId
                        ));

                Long resolvedCaptureId = resolveCaptureId(request.captureId(), jobPostingId);

                SavedJobEntity savedJob = jobCaptureMapper.toSavedJobEntity(
                        userId,
                        posting,
                        resolvedCaptureId,
                        SavedJobStatus.SAVED
                );

                SavedJobEntity persisted = savedJobRepository.saveAndFlush(savedJob);
                log.info("Saved job posting [userId={}, jobPostingId={}, savedJobId={}]",
                        userId, jobPostingId, persisted.getId());
                return jobQueryMapper.toSavedJobSummaryResponse(persisted);
            });

            if (response == null) {
                throw new IllegalStateException("Failed to save job posting with id: " + jobPostingId);
            }
            return response;
        } catch (DataIntegrityViolationException ex) {
            // Fresh transaction so rollback-only state doesn't break the fallback lookup
            return transactionTemplate.execute(status ->
                    savedJobRepository.findByUserIdAndJobPostingId(userId, jobPostingId)
                            .map(jobQueryMapper::toSavedJobSummaryResponse)
                            .orElseThrow(() -> ex)
            );
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<SavedJobSummaryResponse> getSavedJobs(
            Long userId,
            SavedJobStatus status,
            WorkMode workMode,
            Pageable pageable
    ) {
        validateUserId(userId);

        Page<SavedJobEntity> page = savedJobRepository.findAllByUserWithFilters(
                userId,
                status,
                workMode,
                pageable
        );

        return jobQueryMapper.toPagedSavedJobsResponse(page);
    }

    @Override
    @Transactional(readOnly = true)
    public SavedJobSummaryResponse getSavedJobById(Long userId, Long savedJobId) {
        validateUserId(userId);
        validateId(savedJobId, "savedJobId");

        SavedJobEntity savedJob = savedJobRepository.findByIdAndUserId(savedJobId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Saved job not found with id: " + savedJobId));

        return jobQueryMapper.toSavedJobSummaryResponse(savedJob);
    }

    @Override
    @Transactional
    public SavedJobSummaryResponse updateSavedJobStatus(
            Long userId,
            Long savedJobId,
            UpdateSavedJobStatusRequest request
    ) {
        validateUserId(userId);
        validateId(savedJobId, "savedJobId");
        if (request == null || request.status() == null) {
            throw new IllegalArgumentException("Saved job status is required");
        }

        SavedJobEntity savedJob = savedJobRepository.findByIdAndUserId(savedJobId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Saved job not found with id: " + savedJobId));

        savedJob.setSavedJobStatus(request.status());
        SavedJobEntity updated = savedJobRepository.save(savedJob);

        log.info("Updated saved job status [userId={}, savedJobId={}, status={}]",
                userId, savedJobId, updated.getSavedJobStatus());
        return jobQueryMapper.toSavedJobSummaryResponse(updated);
    }

    @Override
    @Transactional
    public void removeSavedJob(Long userId, Long savedJobId) {
        validateUserId(userId);
        validateId(savedJobId, "savedJobId");

        SavedJobEntity savedJob = savedJobRepository.findByIdAndUserId(savedJobId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Saved job not found with id: " + savedJobId));

        Long jobPostingId = savedJob.getJobPosting() != null ? savedJob.getJobPosting().getId() : null;

        // Detach any linked application so deleting the bookmark does not delete or break the application
        if (savedJob.getJobApplication() != null) {
            savedJob.getJobApplication().setSavedJob(null);
            savedJob.setJobApplication(null);
        }

        savedJobRepository.delete(savedJob);
        runAfterCommit(() -> analyticsServiceClient.decrementSavedJobCountSilently(
                userId,
                savedJobId,
                jobPostingId
        ));

        log.info("Removed saved job [userId={}, savedJobId={}]", userId, savedJobId);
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

    private void ensureUserHasAccess(Long userId, Long jobPostingId) {
        boolean hasAccess = savedJobRepository.findByUserIdAndJobPostingId(userId, jobPostingId).isPresent()
                || jobCaptureRepository.findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId)
                .map(c -> userId.equals(c.getUserId()))
                .orElse(false);

        if (!hasAccess) {
            throw new ResourceNotFoundException("Job posting not found with id: " + jobPostingId);
        }
    }

    private Long resolveCaptureId(Long requestedCaptureId, Long jobPostingId) {
        if (requestedCaptureId != null) {
            JobCaptureEntity capture = jobCaptureRepository.findById(requestedCaptureId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Job capture not found with id: " + requestedCaptureId
                    ));
            if (capture.getJobPosting() == null || !capture.getJobPosting().getId().equals(jobPostingId)) {
                throw new IllegalArgumentException(
                        "Capture " + requestedCaptureId + " does not belong to jobPostingId " + jobPostingId
                );
            }
            return capture.getId();
        }

        return jobCaptureRepository.findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId)
                .map(JobCaptureEntity::getId)
                .orElse(null);
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
    }

    private void validateId(Long id, String fieldName) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Valid " + fieldName + " is required");
        }
    }
}
