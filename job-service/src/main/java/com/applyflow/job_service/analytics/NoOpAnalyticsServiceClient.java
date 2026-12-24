package com.applyflow.job_service.analytics;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(name = "analytics-service-enabled", havingValue = "false")
public class NoOpAnalyticsServiceClient implements AnalyticsServiceClient {

    @Override
    public void decrementSavedJobCountSilently(Long userId, Long savedJobId, Long jobPostingId) {
        log.info("Analytics service disabled; skipping saved job decrement [userId={}, savedJobId={}]",
                userId, savedJobId);
    }

    @Override
    public void decrementApplicationSubmittedSilently(
            Long userId,
            Long applicationId,
            Long jobPostingId,
            String companyName
    ) {
        log.info("Analytics service disabled; skipping application decrement [userId={}, applicationId={}]",
                userId, applicationId);
    }
}