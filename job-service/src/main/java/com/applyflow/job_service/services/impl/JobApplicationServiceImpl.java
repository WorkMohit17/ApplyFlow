package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.analytics.AnalyticsServiceClient;
import com.applyflow.job_service.dtos.events.ApplicationSelectedEventDTO;
import com.applyflow.job_service.dtos.events.ApplicationSubmittedEventDTO;
import com.applyflow.job_service.dtos.request.CreateApplicationRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationResumeRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationStatusRequest;
import com.applyflow.job_service.dtos.response.ApplicationDetailResponse;
import com.applyflow.job_service.dtos.response.ApplicationSummaryResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.entities.JobApplicationEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.ApplicationStatus;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.exceptions.DuplicateApplicationException;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.kafka.producer.JobEventPublisher;
import com.applyflow.job_service.mappers.JobApplicationMapper;
import com.applyflow.job_service.repositories.JobApplicationRepository;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.SavedJobRepository;
import com.applyflow.job_service.services.JobApplicationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobApplicationServiceImpl implements JobApplicationService {

    private final JobApplicationRepository jobApplicationRepository;
    private final JobPostingRepository jobPostingRepository;
    private final SavedJobRepository savedJobRepository;
    private final JobApplicationMapper jobApplicationMapper;
    private final JobEventPublisher jobEventPublisher;
    private final AnalyticsServiceClient analyticsServiceClient;

    @Override
    @Transactional
    public ApplicationDetailResponse createApplication(Long userId, CreateApplicationRequest request) {
        validateUserId(userId);
        if (request == null || request.jobPostingId() == null || request.jobPostingId() <= 0) {
            throw new IllegalArgumentException("Valid jobPostingId is required");
        }

        Long jobPostingId = request.jobPostingId();

        if (jobApplicationRepository.existsByUserIdAndJobPostingId(userId, jobPostingId)) {
            throw new DuplicateApplicationException(
                    "You have already created an application for job posting id: " + jobPostingId
            );
        }

        if (request.savedJobId() != null
                && jobApplicationRepository.existsByUserIdAndSavedJobId(userId, request.savedJobId())) {
            throw new DuplicateApplicationException(
                    "An application is already linked to saved job id: " + request.savedJobId()
            );
        }

        JobPostingEntity jobPosting = jobPostingRepository.findByIdWithDetails(jobPostingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));

        SavedJobEntity savedJob = resolveSavedJobForApplication(userId, jobPostingId, request.savedJobId());
        ApplicationStatus defaultStatus = resolveDefaultApplicationStatus();

        JobApplicationEntity application = jobApplicationMapper.toEntity(
                request,
                userId,
                jobPosting,
                savedJob,
                defaultStatus
        );

        if (savedJob != null) {
            syncSavedJobStatusOnApplied(savedJob, application.getStatus());
        }

        JobApplicationEntity persisted;
        try {
            persisted = jobApplicationRepository.saveAndFlush(application);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateApplicationException(
                    "Duplicate application detected for job posting id: " + jobPostingId
            );
        }

        ApplicationSelectedEventDTO selectedEvent = jobApplicationMapper.toApplicationSelectedEvent(persisted);
        ApplicationSubmittedEventDTO submittedEvent = isSubmittedStatus(persisted.getStatus())
                ? jobApplicationMapper.toApplicationSubmittedEvent(persisted)
                : null;

        runAfterCommit(() -> {
            jobEventPublisher.publishApplicationSelected(selectedEvent);
            if (submittedEvent != null) {
                jobEventPublisher.publishApplicationSubmitted(submittedEvent);
            }
        });

        log.info("Created job application [userId={}, applicationId={}, jobPostingId={}, status={}]",
                userId, persisted.getId(), jobPostingId, persisted.getStatus());

        return jobApplicationMapper.toDetailResponse(persisted);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<ApplicationSummaryResponse> getUserApplications(
            Long userId,
            ApplicationStatus status,
            String companyName,
            Pageable pageable
    ) {
        validateUserId(userId);
        String normalizedCompanyFilter = (companyName != null && !companyName.isBlank())
                ? companyName.trim()
                : null;

        Page<JobApplicationEntity> page = jobApplicationRepository.findAllByUserWithFilters(
                userId,
                status,
                normalizedCompanyFilter,
                pageable
        );

        return jobApplicationMapper.toPagedSummaryResponse(page);
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationDetailResponse getApplicationDetail(Long userId, Long applicationId) {
        validateUserId(userId);
        validateId(applicationId);

        JobApplicationEntity application = jobApplicationRepository.findWithDetailsByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Job application not found with id: " + applicationId));

        return jobApplicationMapper.toDetailResponse(application);
    }

    @Override
    @Transactional
    public ApplicationDetailResponse updateApplicationStatus(
            Long userId,
            Long applicationId,
            UpdateApplicationStatusRequest request
    ) {
        validateUserId(userId);
        validateId(applicationId);
        if (request == null || request.status() == null) {
            throw new IllegalArgumentException("Application status is required");
        }

        JobApplicationEntity application = jobApplicationRepository.findWithDetailsByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Job application not found with id: " + applicationId));

        ApplicationStatus previousStatus = application.getStatus();
        ApplicationStatus nextStatus = request.status();

        application.setStatus(nextStatus);
        if (application.getSavedJob() != null) {
            syncSavedJobStatusOnApplied(application.getSavedJob(), nextStatus);
        }

        JobApplicationEntity updated = jobApplicationRepository.save(application);

        if (!isSubmittedStatus(previousStatus) && isSubmittedStatus(nextStatus)) {
            ApplicationSubmittedEventDTO submittedEvent = jobApplicationMapper.toApplicationSubmittedEvent(updated);
            runAfterCommit(() -> jobEventPublisher.publishApplicationSubmitted(submittedEvent));
        }

        log.info("Updated application status [userId={}, applicationId={}, from={}, to={}]",
                userId, applicationId, previousStatus, nextStatus);

        return jobApplicationMapper.toDetailResponse(updated);
    }

    @Override
    @Transactional
    public ApplicationDetailResponse updateApplicationResume(
            Long userId,
            Long applicationId,
            UpdateApplicationResumeRequest request
    ) {
        validateUserId(userId);
        validateId(applicationId);
        if (request == null || request.profileId() == null || request.resumeId() == null) {
            throw new IllegalArgumentException("Valid profileId and resumeId are required");
        }

        JobApplicationEntity application = jobApplicationRepository.findWithDetailsByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Job application not found with id: " + applicationId));

        jobApplicationMapper.updateResume(application, request);
        JobApplicationEntity updated = jobApplicationRepository.save(application);

        ApplicationSelectedEventDTO selectedEvent = jobApplicationMapper.toApplicationSelectedEvent(updated);
        runAfterCommit(() -> jobEventPublisher.publishApplicationSelected(selectedEvent));

        log.info("Updated application resume [userId={}, applicationId={}, profileId={}, resumeId={}]",
                userId, applicationId, updated.getProfileId(), updated.getResumeId());

        return jobApplicationMapper.toDetailResponse(updated);
    }

    @Override
    @Transactional
    public void deleteApplication(Long userId, Long applicationId) {
        validateUserId(userId);
        validateId(applicationId);

        JobApplicationEntity application = jobApplicationRepository.findWithDetailsByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Job application not found with id: " + applicationId));

        Long jobPostingId = application.getJobPosting() != null ? application.getJobPosting().getId() : null;
        String companyName = application.getCompanyName();
        boolean countsAsSubmitted = !isPreSubmissionStatus(application.getStatus());

        if (application.getSavedJob() != null) {
            application.getSavedJob().setJobApplication(null);
            application.setSavedJob(null);
        }

        jobApplicationRepository.delete(application);

        if (countsAsSubmitted) {
            runAfterCommit(() -> analyticsServiceClient.decrementApplicationSubmittedSilently(
                    userId,
                    applicationId,
                    jobPostingId,
                    companyName
            ));
        }

        log.info("Deleted job application [userId={}, applicationId={}, countsAsSubmitted={}]",
                userId, applicationId, countsAsSubmitted);
    }

    private boolean isPreSubmissionStatus(ApplicationStatus status) {
        if (status == null) {
            return true;
        }
        String name = status.name().toUpperCase(Locale.ROOT);
        // Adjust if your ApplicationStatus enum defines additional pre-submission states
        return name.equals("DRAFT") || name.equals("SAVED") || name.equals("SELECTED") || name.equals("PENDING");
    }

    private SavedJobEntity resolveSavedJobForApplication(Long userId, Long jobPostingId, Long requestedSavedJobId) {
        if (requestedSavedJobId != null) {
            SavedJobEntity savedJob = savedJobRepository.findByIdAndUserId(requestedSavedJobId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Saved job not found with id: " + requestedSavedJobId
                    ));
            if (savedJob.getJobPosting() != null && !savedJob.getJobPosting().getId().equals(jobPostingId)) {
                throw new IllegalArgumentException(
                        "Saved job " + requestedSavedJobId + " does not match jobPostingId " + jobPostingId
                );
            }
            if (savedJob.getJobApplication() != null) {
                throw new DuplicateApplicationException(
                        "Saved job " + requestedSavedJobId + " already has a linked application"
                );
            }
            return savedJob;
        }

        Optional<SavedJobEntity> existingSavedOpt = savedJobRepository
                .findByUserIdAndJobPostingId(userId, jobPostingId);
        if (existingSavedOpt.isPresent() && existingSavedOpt.get().getJobApplication() == null) {
            return existingSavedOpt.get();
        }
        return null;
    }

    private void syncSavedJobStatusOnApplied(SavedJobEntity savedJob, ApplicationStatus applicationStatus) {
        if (!isSubmittedStatus(applicationStatus)) {
            return;
        }
        Arrays.stream(SavedJobStatus.values())
                .filter(s -> s.name().equalsIgnoreCase("APPLIED"))
                .findFirst()
                .ifPresent(savedJob::setSavedJobStatus);
    }

    private ApplicationStatus resolveDefaultApplicationStatus() {
        return Arrays.stream(ApplicationStatus.values())
                .filter(s -> s.name().equalsIgnoreCase("APPLIED") || s.name().equalsIgnoreCase("SUBMITTED"))
                .findFirst()
                .orElse(ApplicationStatus.values()[0]);
    }

    private boolean isSubmittedStatus(ApplicationStatus status) {
        if (status == null) {
            return false;
        }
        String name = status.name().toUpperCase(Locale.ROOT);
        return name.equals("APPLIED") || name.equals("SUBMITTED");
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

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
    }

    private void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Valid " + "applicationId" + " is required");
        }
    }
}