package com.applyflow.analytics_service.services.impl;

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
import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import com.applyflow.analytics_service.entities.UserLocationStatsEntity;
import com.applyflow.analytics_service.entities.UserMissingSkillStatsEntity;
import com.applyflow.analytics_service.entities.UserRecentActivitiesEntity;
import com.applyflow.analytics_service.entities.UserRequestedSkillStatsEntity;
import com.applyflow.analytics_service.mappers.AnalyticsMapper;
import com.applyflow.analytics_service.repositories.UserAnalyticsSummaryRepository;
import com.applyflow.analytics_service.repositories.UserCompanyStatsRepository;
import com.applyflow.analytics_service.repositories.UserLocationStatsRepository;
import com.applyflow.analytics_service.repositories.UserMissingSkillStatsRepository;
import com.applyflow.analytics_service.repositories.UserRecentActivitiesRepository;
import com.applyflow.analytics_service.repositories.UserRequestedSkillStatsRepository;
import com.applyflow.analytics_service.services.AnalyticsQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnalyticsQueryServiceImpl implements AnalyticsQueryService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_LIST_SIZE = 10;
    private static final int DEFAULT_SKILL_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DASHBOARD_TOP_LIMIT = 5;
    private static final int DASHBOARD_RECENT_ACTIVITY_LIMIT = 10;

    private final UserAnalyticsSummaryRepository summaryRepository;
    private final UserCompanyStatsRepository companyStatsRepository;
    private final UserLocationStatsRepository locationStatsRepository;
    private final UserMissingSkillStatsRepository missingSkillStatsRepository;
    private final UserRequestedSkillStatsRepository requestedSkillStatsRepository;
    private final UserRecentActivitiesRepository recentActivitiesRepository;
    private final AnalyticsMapper analyticsMapper;

    @Override
    public DashboardOverviewResponse getDashboardOverview(Long userId) {
        validateUserId(userId);

        UserAnalyticsSummaryResponse summary = getUserSummary(userId);

        List<UserCompanyStatsEntity> topCompanies = companyStatsRepository.findByUserIdAndSearch(
                userId,
                null,
                PageRequest.of(0, DASHBOARD_TOP_LIMIT, defaultCompanySort())
        ).getContent();

        List<UserLocationStatsEntity> topLocations = locationStatsRepository.findByUserIdAndSearch(
                userId,
                null,
                PageRequest.of(0, DASHBOARD_TOP_LIMIT, defaultLocationSort())
        ).getContent();

        List<UserMissingSkillStatsEntity> topMissingSkills = missingSkillStatsRepository.findByUserIdWithFilters(
                userId,
                null,
                null,
                PageRequest.of(0, DASHBOARD_TOP_LIMIT, resolveMissingSkillSort(null))
        ).getContent();

        List<UserRequestedSkillStatsEntity> topRequestedSkills = requestedSkillStatsRepository.findByUserIdWithFilters(
                userId,
                null,
                null,
                PageRequest.of(0, DASHBOARD_TOP_LIMIT, resolveRequestedSkillSort(null))
        ).getContent();

        List<UserRecentActivitiesEntity> recentActivities = recentActivitiesRepository.findByUserIdWithFilters(
                userId,
                null,
                null,
                null,
                null,
                PageRequest.of(0, DASHBOARD_RECENT_ACTIVITY_LIMIT, defaultActivitySort())
        ).getContent();

        return analyticsMapper.toDashboardOverviewResponse(
                summary,
                topCompanies,
                topLocations,
                topMissingSkills,
                topRequestedSkills,
                recentActivities
        );
    }

    @Override
    public UserAnalyticsSummaryResponse getUserSummary(Long userId) {
        validateUserId(userId);
        return summaryRepository.findById(userId)
                .map(analyticsMapper::toSummaryResponse)
                .orElseGet(() -> analyticsMapper.toEmptySummaryResponse(userId));
    }

    @Override
    public PagedResponse<CompanyStatsResponse> getCompanyStats(
            Long userId,
            String search,
            AnalyticsPageRequest pageRequest
    ) {
        validateUserId(userId);

        int page = pageRequest != null ? pageRequest.getPage() : DEFAULT_PAGE;
        int size = pageRequest != null ? pageRequest.getSize() : DEFAULT_LIST_SIZE;
        Pageable pageable = buildPageable(page, size, defaultCompanySort());

        Page<UserCompanyStatsEntity> result = companyStatsRepository.findByUserIdAndSearch(
                userId,
                normalizeOptionalFilter(search),
                pageable
        );
        return analyticsMapper.toPagedCompanyStatsResponse(result);
    }

    @Override
    public PagedResponse<LocationStatsResponse> getLocationStats(
            Long userId,
            String search,
            AnalyticsPageRequest pageRequest
    ) {
        validateUserId(userId);

        int page = pageRequest != null ? pageRequest.getPage() : DEFAULT_PAGE;
        int size = pageRequest != null ? pageRequest.getSize() : DEFAULT_LIST_SIZE;
        Pageable pageable = buildPageable(page, size, defaultLocationSort());

        Page<UserLocationStatsEntity> result = locationStatsRepository.findByUserIdAndSearch(
                userId,
                normalizeOptionalFilter(search),
                pageable
        );
        return analyticsMapper.toPagedLocationStatsResponse(result);
    }

    @Override
    public PagedResponse<MissingSkillStatsResponse> getMissingSkillStats(
            Long userId,
            SkillStatsQueryRequest query
    ) {
        validateUserId(userId);

        SkillStatsQueryRequest effective = query != null ? query : new SkillStatsQueryRequest();
        int size = effective.getSize() > 0 ? effective.getSize() : DEFAULT_SKILL_SIZE;
        Pageable pageable = buildPageable(effective.getPage(), size, resolveMissingSkillSort(effective.getSortBy()));

        Page<UserMissingSkillStatsEntity> result = missingSkillStatsRepository.findByUserIdWithFilters(
                userId,
                normalizeOptionalFilter(effective.getCategory()),
                normalizeOptionalFilter(effective.getSearch()),
                pageable
        );
        return analyticsMapper.toPagedMissingSkillStatsResponse(result);
    }

    @Override
    public PagedResponse<RequestedSkillStatsResponse> getRequestedSkillStats(
            Long userId,
            SkillStatsQueryRequest query
    ) {
        validateUserId(userId);

        SkillStatsQueryRequest effective = query != null ? query : new SkillStatsQueryRequest();
        int size = effective.getSize() > 0 ? effective.getSize() : DEFAULT_SKILL_SIZE;
        Pageable pageable = buildPageable(effective.getPage(), size, resolveRequestedSkillSort(effective.getSortBy()));

        Page<UserRequestedSkillStatsEntity> result = requestedSkillStatsRepository.findByUserIdWithFilters(
                userId,
                normalizeOptionalFilter(effective.getCategory()),
                normalizeOptionalFilter(effective.getSearch()),
                pageable
        );
        return analyticsMapper.toPagedRequestedSkillStatsResponse(result);
    }

    @Override
    public PagedResponse<RecentActivityResponse> getRecentActivities(
            Long userId,
            RecentActivityQueryRequest query
    ) {
        validateUserId(userId);

        RecentActivityQueryRequest effective = query != null ? query : new RecentActivityQueryRequest();
        if (effective.getFrom() != null && effective.getTo() != null
                && effective.getFrom().isAfter(effective.getTo())) {
            throw new IllegalArgumentException("'from' date-time must not be after 'to' date-time.");
        }

        int size = effective.getSize() > 0 ? effective.getSize() : DEFAULT_SKILL_SIZE;
        Pageable pageable = buildPageable(effective.getPage(), size, defaultActivitySort());

        Page<UserRecentActivitiesEntity> result = recentActivitiesRepository.findByUserIdWithFilters(
                userId,
                effective.getActivityType(),
                effective.getReferenceType(),
                effective.getFrom(),
                effective.getTo(),
                pageable
        );
        return analyticsMapper.toPagedRecentActivitiesResponse(result);
    }

    private Sort defaultCompanySort() {
        return Sort.by(Sort.Order.desc("jobCount"), Sort.Order.desc("appliedCount"), Sort.Order.asc("companyName"));
    }

    private Sort defaultLocationSort() {
        return Sort.by(Sort.Order.desc("jobCount"), Sort.Order.asc("location"));
    }

    private Sort defaultActivitySort() {
        return Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));
    }

    private Sort resolveMissingSkillSort(String sortBy) {
        String key = sortBy != null ? sortBy.trim().toLowerCase(Locale.ROOT) : "";
        return switch (key) {
            case "highimportancecount", "high_importance_count" -> Sort.by(
                    Sort.Order.desc("highImportanceCount"),
                    Sort.Order.desc("missingCount"),
                    Sort.Order.asc("skillName")
            );
            case "skillname", "skill_name" -> Sort.by(Sort.Order.asc("skillName"));
            case "updatedat", "updated_at" -> Sort.by(Sort.Order.desc("updatedAt"));
            default -> Sort.by(
                    Sort.Order.desc("missingCount"),
                    Sort.Order.desc("highImportanceCount"),
                    Sort.Order.asc("skillName")
            );
        };
    }

    private Sort resolveRequestedSkillSort(String sortBy) {
        String key = sortBy != null ? sortBy.trim().toLowerCase(Locale.ROOT) : "";
        return switch (key) {
            case "requiredcount", "required_count" -> Sort.by(
                    Sort.Order.desc("requiredCount"),
                    Sort.Order.desc("requestCount"),
                    Sort.Order.asc("skillName")
            );
            case "preferredcount", "preferred_count" -> Sort.by(
                    Sort.Order.desc("preferredCount"),
                    Sort.Order.desc("requestCount"),
                    Sort.Order.asc("skillName")
            );
            case "skillname", "skill_name" -> Sort.by(Sort.Order.asc("skillName"));
            case "updatedat", "updated_at" -> Sort.by(Sort.Order.desc("updatedAt"));
            default -> Sort.by(
                    Sort.Order.desc("requestCount"),
                    Sort.Order.desc("requiredCount"),
                    Sort.Order.asc("skillName")
            );
        };
    }

    private Pageable buildPageable(int page, int size, Sort sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize, sort);
    }

    private String normalizeOptionalFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required.");
        }
    }
}