package com.applyflow.job_service.controllers;

import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import com.applyflow.job_service.dtos.response.JobCaptureResponse;
import com.applyflow.job_service.dtos.response.JobExtractionStatusResponse;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.services.JobCaptureService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/captures")
@RequiredArgsConstructor
public class JobCaptureController {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";

    private final JobCaptureService jobCaptureService;

    @PostMapping
    public ResponseEntity<JobCaptureResponse> captureJob(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody JobCaptureRequest request
    ) {
        JobCaptureResponse response = jobCaptureService.captureJob(request, userId, idempotencyKey);

        HttpStatus status;
        if (response.deduplicated()) {
            status = HttpStatus.OK;
        } else if (response.captureStatus() == ExtractionStatus.PENDING) {
            status = HttpStatus.ACCEPTED;
        } else {
            status = HttpStatus.CREATED;
        }

        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{jobCaptureId}/status")
    public ResponseEntity<JobExtractionStatusResponse> getCaptureStatus(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long jobCaptureId
    ) {
        return ResponseEntity.ok(jobCaptureService.getCaptureStatus(userId, jobCaptureId));
    }

    @PostMapping("/job-postings/{jobPostingId}/extract")
    public ResponseEntity<JobExtractionStatusResponse> triggerManualExtraction(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long jobPostingId
    ) {
        JobExtractionStatusResponse response = jobCaptureService.triggerManualExtraction(userId, jobPostingId);
        HttpStatus status = response.extractionStatus() == ExtractionStatus.PENDING
                ? HttpStatus.ACCEPTED
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }
}
