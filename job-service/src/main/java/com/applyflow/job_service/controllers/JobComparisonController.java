package com.applyflow.job_service.controllers;

import com.applyflow.job_service.dtos.request.JobComparisonRequest;
import com.applyflow.job_service.dtos.response.JobComparisonResponse;
import com.applyflow.job_service.dtos.response.PagedResponse;
import com.applyflow.job_service.enums.ComparisonStatus;
import com.applyflow.job_service.services.JobComparisonService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/comparisons")
@RequiredArgsConstructor
public class JobComparisonController {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final int MAX_PAGE_SIZE = 100;

    private final JobComparisonService jobComparisonService;

    @PostMapping
    public ResponseEntity<JobComparisonResponse> requestComparison(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @RequestBody JobComparisonRequest request
    ) {
        JobComparisonResponse response = jobComparisonService.requestComparison(userId, request);
        HttpStatus status = response.status() == ComparisonStatus.COMPLETED
                ? HttpStatus.OK
                : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{comparisonId}")
    public ResponseEntity<JobComparisonResponse> getComparisonById(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long comparisonId
    ) {
        return ResponseEntity.ok(jobComparisonService.getComparisonById(userId, comparisonId));
    }

    @GetMapping("/lookup")
    public ResponseEntity<JobComparisonResponse> getComparisonByResumeAndJob(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam Long resumeId,
            @RequestParam Long jobPostingId
    ) {
        return ResponseEntity.ok(
                jobComparisonService.getComparisonByResumeAndJob(userId, resumeId, jobPostingId)
        );
    }

    @GetMapping
    public ResponseEntity<PagedResponse<JobComparisonResponse>> getUserComparisons(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending());
        return ResponseEntity.ok(jobComparisonService.getUserComparisons(userId, pageable));
    }
}