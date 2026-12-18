package com.applyflow.job_service.dtos.request;

import com.applyflow.job_service.enums.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record CreateApplicationRequest(
        @NotNull(message = "Job posting ID is required")
        Long jobPostingId,

        Long savedJobId,

        @NotNull(message = "Profile ID is required")
        Long profileId,

        @NotNull(message = "Resume ID is required")
        Long resumeId,

        @Size(max = 255, message = "Selected resume name must not exceed 255 characters")
        String selectedResumeName,

        @Size(max = 200, message = "Job title must not exceed 200 characters")
        String jobTitle,

        @Size(max = 1000, message = "Job URL must not exceed 1000 characters")
        String jobUrl,

        @Size(max = 150, message = "Company name must not exceed 150 characters")
        String companyName,

        ApplicationStatus status,

        LocalDateTime appliedAt
) {
}