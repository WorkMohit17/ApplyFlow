package com.applyflow.job_service.services;

import com.applyflow.job_service.dtos.request.CreateApplicationRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationResumeRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationStatusRequest;
import com.applyflow.job_service.dtos.response.ApplicationDetailResponse;
import com.applyflow.job_service.dtos.response.ApplicationSummaryResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.enums.ApplicationStatus;
import org.springframework.data.domain.Pageable;

public interface JobApplicationService {
    ApplicationDetailResponse createApplication(Long userId, CreateApplicationRequest request);
    PagedResponse<ApplicationSummaryResponse> getUserApplications(Long userId, ApplicationStatus status, String companyName, Pageable pageable);
    ApplicationDetailResponse getApplicationDetail(Long userId, Long applicationId);
    ApplicationDetailResponse updateApplicationStatus(Long userId, Long applicationId, UpdateApplicationStatusRequest request);
    ApplicationDetailResponse updateApplicationResume(Long userId, Long applicationId, UpdateApplicationResumeRequest request);
    void deleteApplication(Long userId, Long applicationId);
}