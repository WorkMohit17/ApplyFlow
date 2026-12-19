package com.applyflow.analytics_service.services;

import com.applyflow.analytics_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionRequestedEnvelope;

public interface JobAnalyticsService {

    void handleJobExtractionRequested(JobExtractionRequestedEnvelope envelope, String topic);
    void handleJobExtractionCompleted(JobExtractionCompletedEnvelope envelope, String topic);
    void handleJobComparisonCompleted(JobComparisonCompletedEnvelope envelope, String topic);
}