package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record ApplicationDetailResponse(
        Long id,
        Long userId,
        Long savedJobId,
        Long profileId,
        Long resumeId,
        String selectedResumeName,
        String jobTitle,
        String jobUrl,
        String companyName,
        ApplicationStatus status,
        JobPostingDetailResponse jobPosting,
        LocalDateTime appliedAt,
        LocalDateTime updatedAt
) {
}