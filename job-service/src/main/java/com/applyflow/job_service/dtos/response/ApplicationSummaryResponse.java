package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record ApplicationSummaryResponse(
        Long id,
        Long savedJobId,
        Long jobPostingId,
        Long resumeId,
        String selectedResumeName,
        String jobTitle,
        String jobUrl,
        String companyName,
        ApplicationStatus status,
        LocalDateTime appliedAt,
        LocalDateTime updatedAt
) {
}