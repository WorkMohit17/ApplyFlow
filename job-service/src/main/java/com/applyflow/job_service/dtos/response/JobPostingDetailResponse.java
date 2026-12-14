package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.EmploymentType;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.WorkMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record JobPostingDetailResponse(
        Long id,
        CompanySummaryResponse company,
        String canonicalUrl,
        String title,
        String location,
        WorkMode workMode,
        EmploymentType employmentType,
        Integer experienceMin,
        Integer experienceMax,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        String salaryCurrency,
        String description,
        Map<String, Object> extractedJson,
        ExtractionStatus extractionStatus,
        String sourceDomain,
        LocalDateTime postedAt,
        List<JobSkillResponse> skills,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}