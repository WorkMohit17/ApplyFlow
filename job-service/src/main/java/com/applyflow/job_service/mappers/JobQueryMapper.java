package com.applyflow.job_service.mappers;

import com.applyflow.job_service.dtos.response.CompanySummaryResponse;
import com.applyflow.job_service.dtos.response.JobComparisonResponse;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.dtos.response.JobPostingDetailResponse;
import com.applyflow.job_service.dtos.response.JobSkillResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.dtos.response.SavedJobSummaryResponse;
import com.applyflow.job_service.entities.CompanyEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.JobPostingSkillEntity;
import com.applyflow.job_service.entities.ResumeJobComparisonEntity;
import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.entities.SkillEntity;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
public class JobQueryMapper {

    public JobExtractionStatusResponse toExtractionStatusResponse(JobPostingEntity posting) {
        return new JobExtractionStatusResponse(
                posting.getId(),
                posting.getExtractionStatus(),
                posting.getExtractionAttemptCount(),
                posting.getExtractionErrorMessage(),
                posting.getUpdatedAt()
        );
    }

    public CompanySummaryResponse toCompanySummaryResponse(CompanyEntity company) {
        if (company == null) {
            return null;
        }
        return new CompanySummaryResponse(
                company.getId(),
                company.getName(),
                company.getDomain()
        );
    }

    public JobSkillResponse toSkillResponse(JobPostingSkillEntity postingSkill) {
        SkillEntity skill = postingSkill.getSkill();
        return new JobSkillResponse(
                postingSkill.getId(),
                skill != null ? skill.getId() : null,
                skill != null ? skill.getName() : null,
                skill != null ? skill.getSlug() : null,
                postingSkill.getSkillType(),
                postingSkill.getSkillImportance()
        );
    }

    public JobPostingDetailResponse toDetailResponse(JobPostingEntity posting) {
        List<JobSkillResponse> skills = posting.getJobPostingSkills() == null
                ? List.of()
                : posting.getJobPostingSkills().stream()
                .sorted(Comparator
                        .comparing(JobPostingSkillEntity::getSkillImportance, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(JobPostingSkillEntity::getSkillType, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toSkillResponse)
                .toList();

        Map<String, Object> extractedJson = posting.getExtractedJson() != null
                ? posting.getExtractedJson()
                : Collections.emptyMap();

        return new JobPostingDetailResponse(
                posting.getId(),
                toCompanySummaryResponse(posting.getCompany()),
                posting.getCanonicalUrl(),
                posting.getTitle(),
                posting.getLocation(),
                posting.getWorkMode(),
                posting.getEmploymentType(),
                posting.getExperienceMin(),
                posting.getExperienceMax(),
                posting.getSalaryMin(),
                posting.getSalaryMax(),
                posting.getSalaryCurrency(),
                posting.getDescription(),
                extractedJson,
                posting.getExtractionStatus(),
                posting.getSourceDomain(),
                posting.getPostedAt(),
                skills,
                posting.getCreatedAt(),
                posting.getUpdatedAt()
        );
    }

    public PagedResponse<JobPostingDetailResponse> toPagedPostingDetailResponse(Page<JobPostingEntity> page) {
        List<JobPostingDetailResponse> content = page.getContent()
                .stream()
                .map(this::toDetailResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public SavedJobSummaryResponse toSavedJobSummaryResponse(SavedJobEntity savedJob) {
        JobPostingEntity posting = savedJob.getJobPosting();
        Long applicationId = savedJob.getJobApplication() != null
                ? savedJob.getJobApplication().getId()
                : null;

        return new SavedJobSummaryResponse(
                savedJob.getId(),
                posting != null ? posting.getId() : null,
                savedJob.getCaptureId(),
                applicationId,
                savedJob.getSavedJobStatus(),
                posting != null ? posting.getExtractionStatus() : null,
                posting != null ? posting.getTitle() : null,
                posting != null ? toCompanySummaryResponse(posting.getCompany()) : null,
                posting != null ? posting.getLocation() : null,
                posting != null ? posting.getWorkMode() : null,
                posting != null ? posting.getEmploymentType() : null,
                posting != null ? posting.getSalaryMin() : null,
                posting != null ? posting.getSalaryMax() : null,
                posting != null ? posting.getSalaryCurrency() : null,
                posting != null ? posting.getCanonicalUrl() : null,
                savedJob.getSavedAt()
        );
    }

    public PagedResponse<SavedJobSummaryResponse> toPagedSavedJobsResponse(Page<SavedJobEntity> page) {
        List<SavedJobSummaryResponse> content = page.getContent()
                .stream()
                .map(this::toSavedJobSummaryResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public JobComparisonResponse toComparisonResponse(ResumeJobComparisonEntity comparison) {
        Long jobPostingId = comparison.getJobPosting() != null
                ? comparison.getJobPosting().getId()
                : null;
        Map<String, Object> report = comparison.getComparisonReport() != null
                ? comparison.getComparisonReport()
                : Collections.emptyMap();

        return new JobComparisonResponse(
                comparison.getId(),
                comparison.getUserId(),
                comparison.getProfileId(),
                comparison.getResumeId(),
                jobPostingId,
                comparison.getStatus(),
                comparison.getMatchPercentage(),
                comparison.getMatchSkillCount(),
                comparison.getMissingSkillCount(),
                report,
                comparison.getAttemptCount(),
                comparison.getErrorMessage(),
                comparison.getCreatedAt(),
                comparison.getUpdatedAt()
        );
    }

    public PagedResponse<JobComparisonResponse> toPagedComparisonResponse(Page<ResumeJobComparisonEntity> page) {
        List<JobComparisonResponse> content = page.getContent()
                .stream()
                .map(this::toComparisonResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}