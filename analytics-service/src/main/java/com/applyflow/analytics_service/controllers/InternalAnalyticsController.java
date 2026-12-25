package com.applyflow.analytics_service.controllers;

import com.applyflow.analytics_service.dtos.request.DecrementApplicationSubmittedRequest;
import com.applyflow.analytics_service.dtos.request.DecrementSavedJobRequest;
import com.applyflow.analytics_service.dtos.response.UserAnalyticsSummaryResponse;
import com.applyflow.analytics_service.services.InternalAnalyticsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/analytics")
@RequiredArgsConstructor
public class InternalAnalyticsController {

    private final InternalAnalyticsService internalAnalyticsService;

    @PostMapping("/saved-jobs/decrement")
    public ResponseEntity<UserAnalyticsSummaryResponse> decrementSavedJobs(
            @Valid @RequestBody DecrementSavedJobRequest request
    ) {
        return ResponseEntity.ok(internalAnalyticsService.decrementSavedJobs(request));
    }

    @PostMapping("/applications/decrement")
    public ResponseEntity<UserAnalyticsSummaryResponse> decrementApplicationsSubmitted(
            @Valid @RequestBody DecrementApplicationSubmittedRequest request
    ) {
        return ResponseEntity.ok(internalAnalyticsService.decrementApplicationsSubmitted(request));
    }
}