package com.applyflow.job_service.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JobCaptureRequest(
        @NotBlank(message = "Page URL is required")
        @Size(max = 1000, message = "Page URL must not exceed 1000 characters")
        String pageUrl,

        @Size(max = 255, message = "Page title must not exceed 255 characters")
        String pageTitle,

        @NotBlank(message = "Raw job text is required")
        String rawText,

        @NotBlank(message = "Idempotency key is required")
        @Size(max = 100, message = "Idempotency key must not exceed 100 characters")
        String idempotencyKey,

        Boolean saveJob
) {
}