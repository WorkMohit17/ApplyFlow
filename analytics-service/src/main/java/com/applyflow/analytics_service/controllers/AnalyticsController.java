package com.applyflow.analytics_service.controllers;

import com.applyflow.analytics_service.dtos.request.AnalyticsPageRequest;
import com.applyflow.analytics_service.dtos.request.RecentActivityQueryRequest;
import com.applyflow.analytics_service.dtos.request.SkillStatsQueryRequest;
import com.applyflow.analytics_service.dtos.response.CompanyStatsResponse;
import com.applyflow.analytics_service.dtos.response.DashboardOverviewResponse;
import com.applyflow.analytics_service.dtos.response.LocationStatsResponse;
import com.applyflow.analytics_service.dtos.response.MissingSkillStatsResponse;
import com.applyflow.analytics_service.dtos.response.PagedResponse;
import com.applyflow.analytics_service.dtos.response.RecentActivityResponse;
import com.applyflow.analytics_service.dtos.response.RequestedSkillStatsResponse;
import com.applyflow.analytics_service.dtos.response.UserAnalyticsSummaryResponse;
import com.applyflow.analytics_service.services.AnalyticsQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private static final String USER_ID_HEADER = "X-User-Id";

    private final AnalyticsQueryService analyticsQueryService;

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardOverviewResponse> getDashboardOverview(
            @RequestHeader(USER_ID_HEADER) Long userId
    ) {
        return ResponseEntity.ok(analyticsQueryService.getDashboardOverview(userId));
    }

    @GetMapping("/summary")
    public ResponseEntity<UserAnalyticsSummaryResponse> getUserSummary(
            @RequestHeader(USER_ID_HEADER) Long userId
    ) {
        return ResponseEntity.ok(analyticsQueryService.getUserSummary(userId));
    }

    @GetMapping("/companies")
    public ResponseEntity<PagedResponse<CompanyStatsResponse>> getCompanyStats(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam(required = false) String search,
            @Valid @ModelAttribute AnalyticsPageRequest pageRequest
    ) {
        return ResponseEntity.ok(analyticsQueryService.getCompanyStats(userId, search, pageRequest));
    }

    @GetMapping("/locations")
    public ResponseEntity<PagedResponse<LocationStatsResponse>> getLocationStats(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestParam(required = false) String search,
            @Valid @ModelAttribute AnalyticsPageRequest pageRequest
    ) {
        return ResponseEntity.ok(analyticsQueryService.getLocationStats(userId, search, pageRequest));
    }

    @GetMapping("/skills/missing")
    public ResponseEntity<PagedResponse<MissingSkillStatsResponse>> getMissingSkillStats(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @ModelAttribute SkillStatsQueryRequest query
    ) {
        return ResponseEntity.ok(analyticsQueryService.getMissingSkillStats(userId, query));
    }

    @GetMapping("/skills/requested")
    public ResponseEntity<PagedResponse<RequestedSkillStatsResponse>> getRequestedSkillStats(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @ModelAttribute SkillStatsQueryRequest query
    ) {
        return ResponseEntity.ok(analyticsQueryService.getRequestedSkillStats(userId, query));
    }

    @GetMapping("/activities")
    public ResponseEntity<PagedResponse<RecentActivityResponse>> getRecentActivities(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @ModelAttribute RecentActivityQueryRequest query
    ) {
        return ResponseEntity.ok(analyticsQueryService.getRecentActivities(userId, query));
    }
}