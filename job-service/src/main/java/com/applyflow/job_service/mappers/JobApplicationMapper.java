package com.applyflow.job_service.mappers;

import com.applyflow.job_service.dtos.events.ApplicationSelectedEventDTO;
import com.applyflow.job_service.dtos.events.ApplicationSubmittedEventDTO;
import com.applyflow.job_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.job_service.dtos.request.CreateApplicationRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationResumeRequest;
import com.applyflow.job_service.dtos.response.ApplicationDetailResponse;
import com.applyflow.job_service.dtos.response.ApplicationSummaryResponse;
import com.applyflow.job_service.dtos.response.JobPostingDetailResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.entities.JobApplicationEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.ApplicationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JobApplicationMapper {

    private final JobQueryMapper jobQueryMapper;

    public JobApplicationEntity toEntity(
            CreateApplicationRequest request,
            Long userId,
            JobPostingEntity jobPosting,
            SavedJobEntity savedJob,
            ApplicationStatus defaultStatus
    ) {
        JobApplicationEntity entity = new JobApplicationEntity();
        entity.setUserId(userId);
        entity.setJobPosting(jobPosting);
        entity.setProfileId(request.profileId());
        entity.setResumeId(request.resumeId());
        entity.setSelectedResumeName(request.selectedResumeName());

        String resolvedTitle = isNotBlank(request.jobTitle())
                ? request.jobTitle().trim()
                : jobPosting.getTitle();
        String resolvedUrl = isNotBlank(request.jobUrl())
                ? request.jobUrl().trim()
                : jobPosting.getCanonicalUrl();
        String resolvedCompanyName = isNotBlank(request.companyName())
                ? request.companyName().trim()
                : (jobPosting.getCompany() != null ? jobPosting.getCompany().getName() : null);

        entity.setJobTitle(resolvedTitle);
        entity.setJobUrl(resolvedUrl);
        entity.setCompanyName(resolvedCompanyName);
        entity.setStatus(request.status() != null ? request.status() : defaultStatus);
        entity.setAppliedAt(request.appliedAt());

        if (savedJob != null) {
            savedJob.setJobApplication(entity);
        }

        return entity;
    }

    public void updateResume(JobApplicationEntity entity, UpdateApplicationResumeRequest request) {
        entity.setProfileId(request.profileId());
        entity.setResumeId(request.resumeId());
        entity.setSelectedResumeName(request.selectedResumeName());
    }

    public ApplicationSummaryResponse toSummaryResponse(JobApplicationEntity entity) {
        Long savedJobId = entity.getSavedJob() != null ? entity.getSavedJob().getId() : null;
        Long jobPostingId = entity.getJobPosting() != null ? entity.getJobPosting().getId() : null;

        return new ApplicationSummaryResponse(
                entity.getId(),
                savedJobId,
                jobPostingId,
                entity.getResumeId(),
                entity.getSelectedResumeName(),
                entity.getJobTitle(),
                entity.getJobUrl(),
                entity.getCompanyName(),
                entity.getStatus(),
                entity.getAppliedAt(),
                entity.getUpdatedAt()
        );
    }

    public PagedResponse<ApplicationSummaryResponse> toPagedSummaryResponse(Page<JobApplicationEntity> page) {
        List<ApplicationSummaryResponse> content = page.getContent()
                .stream()
                .map(this::toSummaryResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public ApplicationDetailResponse toDetailResponse(JobApplicationEntity entity) {
        Long savedJobId = entity.getSavedJob() != null ? entity.getSavedJob().getId() : null;
        JobPostingDetailResponse jobPostingDetail = entity.getJobPosting() != null
                ? jobQueryMapper.toDetailResponse(entity.getJobPosting())
                : null;

        return new ApplicationDetailResponse(
                entity.getId(),
                entity.getUserId(),
                savedJobId,
                entity.getProfileId(),
                entity.getResumeId(),
                entity.getSelectedResumeName(),
                entity.getJobTitle(),
                entity.getJobUrl(),
                entity.getCompanyName(),
                entity.getStatus(),
                jobPostingDetail,
                entity.getAppliedAt(),
                entity.getUpdatedAt()
        );
    }

    public ApplicationSelectedEventDTO toApplicationSelectedEvent(JobApplicationEntity entity) {
        return ApplicationSelectedEventDTO.builder()
                .userId(entity.getUserId())
                .applicationId(entity.getId())
                .savedJobId(entity.getSavedJob() != null ? entity.getSavedJob().getId() : null)
                .jobPostingId(entity.getJobPosting() != null ? entity.getJobPosting().getId() : null)
                .profileId(entity.getProfileId())
                .resumeId(entity.getResumeId())
                .selectedResumeName(entity.getSelectedResumeName())
                .jobTitle(entity.getJobTitle())
                .companyName(entity.getCompanyName())
                .selectedAt(DomainEventEnvelopeDTO.formatUtc(LocalDateTime.now()))
                .build();
    }

    public ApplicationSubmittedEventDTO toApplicationSubmittedEvent(JobApplicationEntity entity) {
        return ApplicationSubmittedEventDTO.builder()
                .userId(entity.getUserId())
                .applicationId(entity.getId())
                .savedJobId(entity.getSavedJob() != null ? entity.getSavedJob().getId() : null)
                .jobPostingId(entity.getJobPosting() != null ? entity.getJobPosting().getId() : null)
                .profileId(entity.getProfileId())
                .resumeId(entity.getResumeId())
                .selectedResumeName(entity.getSelectedResumeName())
                .jobTitle(entity.getJobTitle())
                .jobUrl(entity.getJobUrl())
                .companyName(entity.getCompanyName())
                .status(entity.getStatus())
                .appliedAt(DomainEventEnvelopeDTO.formatUtc(entity.getAppliedAt()))
                .build();
    }

    private boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}