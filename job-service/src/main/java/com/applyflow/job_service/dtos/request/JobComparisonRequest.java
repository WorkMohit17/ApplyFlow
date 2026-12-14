package com.applyflow.job_service.dtos.request;

import jakarta.validation.constraints.NotNull;

public record JobComparisonRequest(
        @NotNull(message = "Job posting ID is required")
        Long jobPostingId,

        @NotNull(message = "Profile ID is required")
        Long profileId,

        @NotNull(message = "Resume ID is required")
        Long resumeId
) {
}