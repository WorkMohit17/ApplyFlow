package com.applyflow.job_service.controllers;

import com.applyflow.job_service.dtos.request.SaveJobRequest;
import com.applyflow.job_service.dtos.request.UpdateSavedJobStatusRequest;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.dtos.response.JobPostingDetailResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.dtos.response.SavedJobSummaryResponse;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.enums.WorkMode;
import com.applyflow.job_service.services.JobQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/jobs")
@RequiredArgsConstructor
public class JobQueryController {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_SORT_FIELD = "savedAt";
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "savedAt", "savedJobStatus");

    private final JobQueryService jobQueryService;

    // Handles GET /jobs (prevents 404 when calling /jobs directly)
    @GetMapping
    public ResponseEntity<PagedResponse<SavedJobSummaryResponse>> getJobs(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam(required = false) SavedJobStatus status,
            @RequestParam(required = false) WorkMode workMode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = DEFAULT_SORT_FIELD) String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        return getSavedJobs(userId, status, workMode, page, size, sortBy, sortDir);
    }

    @GetMapping("/{jobPostingId}")
    public ResponseEntity<JobPostingDetailResponse> getJobPostingDetails(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long jobPostingId
    ) {
        return ResponseEntity.ok(jobQueryService.getJobPostingDetails(userId, jobPostingId));
    }

    @GetMapping("/{jobPostingId}/extraction-status")
    public ResponseEntity<JobExtractionStatusResponse> getExtractionStatus(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long jobPostingId
    ) {
        return ResponseEntity.ok(jobQueryService.getExtractionStatus(userId, jobPostingId));
    }

    @PostMapping("/saved")
    public ResponseEntity<SavedJobSummaryResponse> saveJob(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @RequestBody SaveJobRequest request
    ) {
        SavedJobSummaryResponse response = jobQueryService.saveJob(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/saved")
    public ResponseEntity<PagedResponse<SavedJobSummaryResponse>> getSavedJobs(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam(required = false) SavedJobStatus status,
            @RequestParam(required = false) WorkMode workMode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = DEFAULT_SORT_FIELD) String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(jobQueryService.getSavedJobs(userId, status, workMode, pageable));
    }

    @GetMapping("/saved/{savedJobId}")
    public ResponseEntity<SavedJobSummaryResponse> getSavedJobById(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long savedJobId
    ) {
        return ResponseEntity.ok(jobQueryService.getSavedJobById(userId, savedJobId));
    }

    @PatchMapping("/saved/{savedJobId}/status")
    public ResponseEntity<SavedJobSummaryResponse> updateSavedJobStatus(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long savedJobId,
            @Valid @RequestBody UpdateSavedJobStatusRequest request
    ) {
        return ResponseEntity.ok(jobQueryService.updateSavedJobStatus(userId, savedJobId, request));
    }

    @DeleteMapping("/saved/{savedJobId}")
    public ResponseEntity<Void> removeSavedJob(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long savedJobId
    ) {
        jobQueryService.removeSavedJob(userId, savedJobId);
        return ResponseEntity.noContent().build();
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        String safeSortBy = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy))
                ? sortBy
                : DEFAULT_SORT_FIELD;
        Sort sort = "asc".equalsIgnoreCase(sortDir)
                ? Sort.by(safeSortBy).ascending()
                : Sort.by(safeSortBy).descending();
        return PageRequest.of(safePage, safeSize, sort);
    }
}
