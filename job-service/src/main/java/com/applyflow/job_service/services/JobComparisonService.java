package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonRequestedEnvelope;
import com.applyflow.job_service.dtos.request.JobComparisonRequest;
import com.applyflow.job_service.dtos.response.JobComparisonResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import org.springframework.data.domain.Pageable;

public interface JobComparisonService {
    JobComparisonResponse requestComparison(Long userId, JobComparisonRequest request);
    JobComparisonResponse getComparisonById(Long userId, Long comparisonId);
    JobComparisonResponse getComparisonByResumeAndJob(Long userId, Long resumeId, Long jobPostingId);
    PagedResponse<JobComparisonResponse> getUserComparisons(Long userId, Pageable pageable);

    void processComparisonRequested(JobComparisonRequestedEnvelope envelope, String topic);
    void processComparisonResult(JobComparisonCompletedEnvelope envelope, String topic);
    void processComparisonFailure(JobComparisonFailedEnvelope envelope, String topic);
}