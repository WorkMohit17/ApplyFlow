package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonRequestedEnvelope;

public interface JobComparisonService {
    void processComparisonRequested(JobComparisonRequestedEnvelope envelope, String topic);
    void processComparisonResult(JobComparisonCompletedEnvelope envelope, String topic);
    void processComparisonFailure(JobComparisonFailedEnvelope envelope, String topic);
}