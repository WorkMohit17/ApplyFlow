package com.applyflow.job_service.enums;

public enum ExtractionStatus {
    RECEIVED,
    DEDUPLICATED,
    EXTRACTION_QUEUED,
    COMPLETED,
    PENDING, WAITING_FOR_CREDITS, PROCESSING, FAILED
}
