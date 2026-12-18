package com.applyflow.job_service.dtos.request;

import com.applyflow.job_service.enums.SavedJobStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateSavedJobStatusRequest(
        @NotNull(message = "Saved job status is required")
        SavedJobStatus status
) {
}