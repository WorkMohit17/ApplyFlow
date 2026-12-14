package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.EmploymentType;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.enums.WorkMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SavedJobSummaryResponse(
        Long id,
        Long jobPostingId,
        Long captureId,
        Long applicationId,
        SavedJobStatus savedJobStatus,
        ExtractionStatus extractionStatus,
        String jobTitle,
        CompanySummaryResponse company,
        String location,
        WorkMode workMode,
        EmploymentType employmentType,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        String salaryCurrency,
        String canonicalUrl,
        LocalDateTime savedAt
) {
}