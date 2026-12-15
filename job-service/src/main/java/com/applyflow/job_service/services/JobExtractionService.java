package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionStartedEnvelope;

public interface JobExtractionService {
    void processExtractionStarted(JobExtractionStartedEnvelope envelope, String topic);
    void processExtractionResult(JobExtractionCompletedEnvelope envelope, String topic);
    void processExtractionFailure(JobExtractionFailedEnvelope envelope, String topic);
}