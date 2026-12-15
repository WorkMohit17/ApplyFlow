package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.request.SaveJobRequest;
import com.applyflow.job_service.dtos.request.UpdateSavedJobStatusRequest;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.dtos.response.JobPostingDetailResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.dtos.response.SavedJobSummaryResponse;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.enums.WorkMode;
import org.springframework.data.domain.Pageable;

public interface JobQueryService {
    JobPostingDetailResponse getJobPostingDetails(Long userId, Long jobPostingId);
    JobExtractionStatusResponse getExtractionStatus(Long userId, Long jobPostingId);
    SavedJobSummaryResponse saveJob(Long userId, SaveJobRequest request);
    PagedResponse<SavedJobSummaryResponse> getSavedJobs(Long userId, SavedJobStatus status, WorkMode workMode, Pageable pageable);
    SavedJobSummaryResponse getSavedJobById(Long userId, Long savedJobId);
    SavedJobSummaryResponse updateSavedJobStatus(Long userId, Long savedJobId, UpdateSavedJobStatusRequest request);
    void removeSavedJob(Long userId, Long savedJobId);
}