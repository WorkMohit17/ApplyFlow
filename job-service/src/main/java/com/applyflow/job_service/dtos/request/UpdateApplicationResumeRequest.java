package com.applyflow.job_service.dtos.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateApplicationResumeRequest(
        @NotNull(message = "Profile ID is required")
        Long profileId,

        @NotNull(message = "Resume ID is required")
        Long resumeId,

        @Size(max = 255, message = "Selected resume name must not exceed 255 characters")
        String selectedResumeName
) {
}