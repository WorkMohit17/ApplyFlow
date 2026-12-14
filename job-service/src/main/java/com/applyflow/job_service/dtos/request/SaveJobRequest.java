package com.applyflow.job_service.dtos.request;

import jakarta.validation.constraints.NotNull;

public record SaveJobRequest(
        @NotNull(message = "Job posting ID is required")
        Long jobPostingId,

        Long captureId
) {
}