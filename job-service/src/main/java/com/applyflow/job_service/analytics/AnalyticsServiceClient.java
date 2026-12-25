package com.applyflow.job_service.analytics;

public interface AnalyticsServiceClient {

    void decrementSavedJobCountSilently(Long userId, Long savedJobId, Long jobPostingId);

    void decrementApplicationSubmittedSilently(
            Long userId,
            Long applicationId,
            Long jobPostingId,
            String companyName
    );
}