package com.applyflow.analytics_service.services.impl;

import com.applyflow.analytics_service.dtos.request.DecrementApplicationSubmittedRequest;
import com.applyflow.analytics_service.dtos.request.DecrementSavedJobRequest;
import com.applyflow.analytics_service.dtos.response.UserAnalyticsSummaryResponse;
import com.applyflow.analytics_service.entities.AnalyticsJobMetadataEntity;
import com.applyflow.analytics_service.entities.UserAnalyticsSummaryEntity;
import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import com.applyflow.analytics_service.repositories.AnalyticsJobMetadataRepository;
import com.applyflow.analytics_service.repositories.UserAnalyticsSummaryRepository;
import com.applyflow.analytics_service.repositories.UserCompanyStatsRepository;
import com.applyflow.analytics_service.services.InternalAnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class InternalAnalyticsServiceImpl implements InternalAnalyticsService {

    private static final int MAX_COMPANY_NAME_LENGTH = 150;

    private final UserAnalyticsSummaryRepository summaryRepository;
    private final UserCompanyStatsRepository companyStatsRepository;
    private final AnalyticsJobMetadataRepository jobMetadataRepository;

    @Override
    @Transactional
    public UserAnalyticsSummaryResponse decrementSavedJobs(DecrementSavedJobRequest request) {
        Long userId = request.getUserId();
        Optional<UserAnalyticsSummaryEntity> summaryOpt = summaryRepository.findById(userId);

        if (summaryOpt.isEmpty()) {
            log.info("No analytics summary found when decrementing saved jobs [userId={}, savedJobId={}]",
                    userId, request.getSavedJobId());
            return emptySummaryResponse(userId);
        }

        UserAnalyticsSummaryEntity summary = summaryOpt.get();
        int updatedCount = Math.max(0, summary.getTotalSavedJobs() - 1);
        summary.setTotalSavedJobs(updatedCount);
        UserAnalyticsSummaryEntity saved = summaryRepository.save(summary);

        log.info("Decremented totalSavedJobs [userId={}, savedJobId={}, jobPostingId={}, newTotal={}]",
                userId, request.getSavedJobId(), request.getJobPostingId(), updatedCount);

        return toSummaryResponse(saved);
    }

    @Override
    @Transactional
    public UserAnalyticsSummaryResponse decrementApplicationsSubmitted(DecrementApplicationSubmittedRequest request) {
        Long userId = request.getUserId();
        Optional<UserAnalyticsSummaryEntity> summaryOpt = summaryRepository.findById(userId);

        if (summaryOpt.isEmpty()) {
            log.info("No analytics summary found when decrementing submitted applications [userId={}, applicationId={}]",
                    userId, request.getApplicationId());
            return emptySummaryResponse(userId);
        }

        UserAnalyticsSummaryEntity summary = summaryOpt.get();
        int updatedSubmitted = Math.max(0, summary.getTotalApplicationSubmitted() - 1);
        summary.setTotalApplicationSubmitted(updatedSubmitted);
        UserAnalyticsSummaryEntity saved = summaryRepository.save(summary);

        String resolvedCompanyName = resolveCompanyName(request.getCompanyName(), request.getJobPostingId());
        if (resolvedCompanyName != null) {
            companyStatsRepository
                    .findByUserSummaryUserIdAndCompanyName(userId, resolvedCompanyName)
                    .ifPresent(companyStat -> decrementCompanyAppliedCount(companyStat, userId, resolvedCompanyName));
        }

        log.info("Decremented totalApplicationSubmitted [userId={}, applicationId={}, company={}, newTotal={}]",
                userId, request.getApplicationId(), resolvedCompanyName, updatedSubmitted);

        return toSummaryResponse(saved);
    }

    private void decrementCompanyAppliedCount(
            UserCompanyStatsEntity companyStat,
            Long userId,
            String companyName
    ) {
        int updatedApplied = Math.max(0, companyStat.getAppliedCount() - 1);
        companyStat.setAppliedCount(updatedApplied);
        companyStatsRepository.save(companyStat);

        log.info("Decremented company appliedCount [userId={}, company={}, newAppliedCount={}]",
                userId, companyName, updatedApplied);
    }

    private String resolveCompanyName(String rawCompanyName, Long jobPostingId) {
        if (rawCompanyName != null && !rawCompanyName.isBlank()) {
            String trimmed = rawCompanyName.trim();
            return trimmed.length() > MAX_COMPANY_NAME_LENGTH
                    ? trimmed.substring(0, MAX_COMPANY_NAME_LENGTH)
                    : trimmed;
        }
        if (jobPostingId == null) {
            return null;
        }
        return jobMetadataRepository.findById(jobPostingId)
                .map(AnalyticsJobMetadataEntity::getCompanyName)
                .filter(name -> !name.isBlank())
                .map(String::trim)
                .orElse(null);
    }

    private UserAnalyticsSummaryResponse toSummaryResponse(UserAnalyticsSummaryEntity entity) {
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

    private UserAnalyticsSummaryResponse emptySummaryResponse(Long userId) {
        return UserAnalyticsSummaryResponse.builder()
                .userId(userId)
                .totalJobsDetected(0)
                .totalSavedJobs(0)
                .totalJobComparisons(0)
                .totalApplicationSelected(0)
                .totalApplicationSubmitted(0)
                .build();
    }
}