package com.applyflow.analytics_service.mappers;

import com.applyflow.analytics_service.dtos.response.CompanyStatsResponse;
import com.applyflow.analytics_service.dtos.response.DashboardOverviewResponse;
import com.applyflow.analytics_service.dtos.response.LocationStatsResponse;
import com.applyflow.analytics_service.dtos.response.MissingSkillStatsResponse;
import com.applyflow.analytics_service.dtos.response.PagedResponse;
import com.applyflow.analytics_service.dtos.response.RecentActivityResponse;
import com.applyflow.analytics_service.dtos.response.RequestedSkillStatsResponse;
import com.applyflow.analytics_service.dtos.response.UserAnalyticsSummaryResponse;
import com.applyflow.analytics_service.entities.UserAnalyticsSummaryEntity;
import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import com.applyflow.analytics_service.entities.UserLocationStatsEntity;
import com.applyflow.analytics_service.entities.UserMissingSkillStatsEntity;
import com.applyflow.analytics_service.entities.UserRecentActivitiesEntity;
import com.applyflow.analytics_service.entities.UserRequestedSkillStatsEntity;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AnalyticsMapper {

    public UserAnalyticsSummaryResponse toSummaryResponse(UserAnalyticsSummaryEntity entity) {
        if (entity == null) {
            return null;
        }

        return UserAnalyticsSummaryResponse.builder()
                .userId(entity.getUserId())
                .totalJobsDetected(entity.getTotalJobsDetected())
                .totalSavedJobs(entity.getTotalSavedJobs())
                .totalJobComparisons(entity.getTotalJobComparisons())
                .totalApplicationSelected(entity.getTotalApplicationSelected())
                .totalApplicationSubmitted(entity.getTotalApplicationSubmitted())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public UserAnalyticsSummaryResponse toEmptySummaryResponse(Long userId) {
        return UserAnalyticsSummaryResponse.builder()
                .userId(userId)
                .totalJobsDetected(0)
                .totalSavedJobs(0)
                .totalJobComparisons(0)
                .totalApplicationSelected(0)
                .totalApplicationSubmitted(0)
                .updatedAt(null)
                .build();
    }

    public CompanyStatsResponse toCompanyStatsResponse(UserCompanyStatsEntity entity) {
        if (entity == null) {
            return null;
        }

        return CompanyStatsResponse.builder()
                .id(entity.getId())
                .companyName(entity.getCompanyName())
                .jobCount(entity.getJobCount())
                .appliedCount(entity.getAppliedCount())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public PagedResponse<CompanyStatsResponse> toPagedCompanyStatsResponse(Page<UserCompanyStatsEntity> page) {
        List<CompanyStatsResponse> content = page.getContent().stream()
                .map(this::toCompanyStatsResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public LocationStatsResponse toLocationStatsResponse(UserLocationStatsEntity entity) {
        if (entity == null) {
            return null;
        }

        return LocationStatsResponse.builder()
                .id(entity.getId())
                .location(entity.getLocation())
                .jobCount(entity.getJobCount())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public PagedResponse<LocationStatsResponse> toPagedLocationStatsResponse(Page<UserLocationStatsEntity> page) {
        List<LocationStatsResponse> content = page.getContent().stream()
                .map(this::toLocationStatsResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public MissingSkillStatsResponse toMissingSkillStatsResponse(UserMissingSkillStatsEntity entity) {
        if (entity == null) {
            return null;
        }

        return MissingSkillStatsResponse.builder()
                .id(entity.getId())
                .normalizedSkill(entity.getNormalizedSkill())
                .skillName(entity.getSkillName())
                .category(entity.getCategory())
                .missingCount(entity.getMissingCount())
                .highImportanceCount(entity.getHighImportanceCount())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public PagedResponse<MissingSkillStatsResponse> toPagedMissingSkillStatsResponse(
            Page<UserMissingSkillStatsEntity> page
    ) {
        List<MissingSkillStatsResponse> content = page.getContent().stream()
                .map(this::toMissingSkillStatsResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public RequestedSkillStatsResponse toRequestedSkillStatsResponse(UserRequestedSkillStatsEntity entity) {
        if (entity == null) {
            return null;
        }

        return RequestedSkillStatsResponse.builder()
                .id(entity.getId())
                .normalizedSkill(entity.getNormalizedSkill())
                .skillName(entity.getSkillName())
                .category(entity.getCategory())
                .requestCount(entity.getRequestCount())
                .requiredCount(entity.getRequiredCount())
                .preferredCount(entity.getPreferredCount())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public PagedResponse<RequestedSkillStatsResponse> toPagedRequestedSkillStatsResponse(
            Page<UserRequestedSkillStatsEntity> page
    ) {
        List<RequestedSkillStatsResponse> content = page.getContent().stream()
                .map(this::toRequestedSkillStatsResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public RecentActivityResponse toRecentActivityResponse(UserRecentActivitiesEntity entity) {
        if (entity == null) {
            return null;
        }

        return RecentActivityResponse.builder()
                .id(entity.getId())
                .activityType(entity.getActivityType())
                .title(entity.getTitle())
                .companyName(entity.getCompanyName())
                .description(entity.getDescription())
                .referenceType(entity.getReferenceType())
                .referenceId(entity.getReferenceId())
                .occurredAt(entity.getOccurredAt())
                .build();
    }

    public PagedResponse<RecentActivityResponse> toPagedRecentActivitiesResponse(
            Page<UserRecentActivitiesEntity> page
    ) {
        List<RecentActivityResponse> content = page.getContent().stream()
                .map(this::toRecentActivityResponse)
                .toList();

        return PagedResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public DashboardOverviewResponse toDashboardOverviewResponse(
            UserAnalyticsSummaryResponse summary,
            List<UserCompanyStatsEntity> topCompanies,
            List<UserLocationStatsEntity> topLocations,
            List<UserMissingSkillStatsEntity> topMissingSkills,
            List<UserRequestedSkillStatsEntity> topRequestedSkills,
            List<UserRecentActivitiesEntity> recentActivities
    ) {
        return DashboardOverviewResponse.builder()
                .summary(summary)
                .topCompanies(topCompanies.stream().map(this::toCompanyStatsResponse).toList())
                .topLocations(topLocations.stream().map(this::toLocationStatsResponse).toList())
                .topMissingSkills(topMissingSkills.stream().map(this::toMissingSkillStatsResponse).toList())
                .topRequestedSkills(topRequestedSkills.stream().map(this::toRequestedSkillStatsResponse).toList())
                .recentActivities(recentActivities.stream().map(this::toRecentActivityResponse).toList())
                .build();
    }
}