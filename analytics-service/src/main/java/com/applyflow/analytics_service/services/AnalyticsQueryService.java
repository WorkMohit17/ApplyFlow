package com.applyflow.analytics_service.services;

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

public interface AnalyticsQueryService {

    DashboardOverviewResponse getDashboardOverview(Long userId);
    UserAnalyticsSummaryResponse getUserSummary(Long userId);
    PagedResponse<CompanyStatsResponse> getCompanyStats(Long userId, String search, AnalyticsPageRequest pageRequest);
    PagedResponse<LocationStatsResponse> getLocationStats(Long userId, String search, AnalyticsPageRequest pageRequest);
    PagedResponse<MissingSkillStatsResponse> getMissingSkillStats(Long userId, SkillStatsQueryRequest query);
    PagedResponse<RequestedSkillStatsResponse> getRequestedSkillStats(Long userId, SkillStatsQueryRequest query);
    PagedResponse<RecentActivityResponse> getRecentActivities(Long userId, RecentActivityQueryRequest query);
}