package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import com.applyflow.job_service.dtos.response.JobCaptureResponse;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;

public interface JobCaptureService {

    JobCaptureResponse captureJob(JobCaptureRequest request, Long authenticatedUserId, String idempotencyKey);
    JobExtractionStatusResponse getCaptureStatus(Long authenticatedUserId, Long jobCaptureId);
    JobExtractionStatusResponse triggerManualExtraction(Long authenticatedUserId, Long jobPostingId);
}