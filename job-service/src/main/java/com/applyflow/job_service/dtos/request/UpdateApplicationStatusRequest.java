package com.applyflow.job_service.dtos.request;

import com.applyflow.job_service.enums.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateApplicationStatusRequest(
        @NotNull(message = "Application status is required")
        ApplicationStatus status
) {
}