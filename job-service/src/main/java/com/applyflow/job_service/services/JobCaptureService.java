package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import com.applyflow.job_service.dtos.response.JobCaptureResponse;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;

public interface JobCaptureService {

    JobCaptureResponse captureJob(JobCaptureRequest request, Long authenticatedUserId, String idempotencyKey);
    JobExtractionStatusResponse triggerManualExtraction(Long authenticatedUserId, Long jobPostingId);
    boolean isExtensionTriggered(JobCaptureRequest request);
    void compensateFailedNewCapture(Long savedJobId, Long jobCaptureId, Long jobPostingId);
}