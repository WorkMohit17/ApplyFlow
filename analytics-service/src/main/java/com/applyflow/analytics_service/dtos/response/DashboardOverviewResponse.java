package com.applyflow.analytics_service.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardOverviewResponse {

    private UserAnalyticsSummaryResponse summary;

    @Builder.Default
    private List<CompanyStatsResponse> topCompanies = new ArrayList<>();

    @Builder.Default
    private List<LocationStatsResponse> topLocations = new ArrayList<>();

    @Builder.Default
    private List<MissingSkillStatsResponse> topMissingSkills = new ArrayList<>();

    @Builder.Default
    private List<RequestedSkillStatsResponse> topRequestedSkills = new ArrayList<>();

    @Builder.Default
    private List<RecentActivityResponse> recentActivities = new ArrayList<>();
}