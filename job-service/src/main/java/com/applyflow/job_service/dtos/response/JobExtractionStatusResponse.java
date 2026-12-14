package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.ExtractionStatus;

import java.time.LocalDateTime;

public record JobExtractionStatusResponse(
        Long jobPostingId,
        ExtractionStatus extractionStatus,
        int extractionAttemptCount,
        String extractionErrorMessage,
        LocalDateTime updatedAt
) {
}