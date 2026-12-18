package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.ExtractionStatus;

import java.time.LocalDateTime;

public record JobCaptureResponse(
        Long captureId,
        Long jobPostingId,
        Long savedJobId,
        String pageUrl,
        String pageTitle,
        ExtractionStatus captureStatus,
        boolean deduplicated,
        LocalDateTime capturedAt
) {
}