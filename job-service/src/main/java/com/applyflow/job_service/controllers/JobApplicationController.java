package com.applyflow.job_service.controllers;

import com.applyflow.job_service.dtos.request.CreateApplicationRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationResumeRequest;
import com.applyflow.job_service.dtos.request.UpdateApplicationStatusRequest;
import com.applyflow.job_service.dtos.response.ApplicationDetailResponse;
import com.applyflow.job_service.dtos.response.ApplicationSummaryResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.enums.ApplicationStatus;
import com.applyflow.job_service.services.JobApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/applications")
@RequiredArgsConstructor
public class JobApplicationController {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final int MAX_PAGE_SIZE = 100;

    private final JobApplicationService jobApplicationService;

    @PostMapping
    public ResponseEntity<ApplicationDetailResponse> createApplication(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @RequestBody CreateApplicationRequest request
    ) {
        ApplicationDetailResponse response = jobApplicationService.createApplication(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PagedResponse<ApplicationSummaryResponse>> getUserApplications(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String companyName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "appliedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(
                jobApplicationService.getUserApplications(userId, status, companyName, pageable)
        );
    }

    @GetMapping("/{applicationId}")
    public ResponseEntity<ApplicationDetailResponse> getApplicationDetail(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long applicationId
    ) {
        return ResponseEntity.ok(jobApplicationService.getApplicationDetail(userId, applicationId));
    }

    @PatchMapping("/{applicationId}/status")
    public ResponseEntity<ApplicationDetailResponse> updateApplicationStatus(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long applicationId,
            @Valid @RequestBody UpdateApplicationStatusRequest request
    ) {
        return ResponseEntity.ok(
                jobApplicationService.updateApplicationStatus(userId, applicationId, request)
        );
    }

    @PatchMapping("/{applicationId}/resume")
    public ResponseEntity<ApplicationDetailResponse> updateApplicationResume(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long applicationId,
            @Valid @RequestBody UpdateApplicationResumeRequest request
    ) {
        return ResponseEntity.ok(
                jobApplicationService.updateApplicationResume(userId, applicationId, request)
        );
    }

    @DeleteMapping("/{applicationId}")
    public ResponseEntity<Void> deleteApplication(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long applicationId
    ) {
        jobApplicationService.deleteApplication(userId, applicationId);
        return ResponseEntity.noContent().build();
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Sort sort = "asc".equalsIgnoreCase(sortDir)
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        return PageRequest.of(safePage, safeSize, sort);
    }
}