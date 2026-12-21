package com.applyflow.analytics_service.mappers;

import com.applyflow.analytics_service.dtos.events.dependents.ComparisonSkillMatchDTO;
import com.applyflow.analytics_service.dtos.events.dependents.ExtractedJobPostingDTO;
import com.applyflow.analytics_service.entities.AnalyticsJobMetadataEntity;
import com.applyflow.analytics_service.entities.ProcessedKafkaEventEntity;
import com.applyflow.analytics_service.entities.UserAnalyticsSummaryEntity;
import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import com.applyflow.analytics_service.entities.UserLocationStatsEntity;
import com.applyflow.analytics_service.entities.UserMissingSkillStatsEntity;
import com.applyflow.analytics_service.entities.UserRecentActivitiesEntity;
import com.applyflow.analytics_service.entities.UserRequestedSkillStatsEntity;
import com.applyflow.analytics_service.enums.ActivityReferenceType;
import com.applyflow.analytics_service.enums.ActivityType;
import com.applyflow.analytics_service.enums.ComparisonSkillImportance;
import com.applyflow.analytics_service.enums.ComparisonSkillStatus;
import com.applyflow.analytics_service.enums.WorkMode;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class AnalyticsEventMapper {

    public static final int MAX_EVENT_ID_LENGTH = 64;
    public static final int MAX_TOPIC_LENGTH = 150;
    public static final int MAX_TITLE_LENGTH = 200;
    public static final int MAX_COMPANY_LENGTH = 150;
    public static final int MAX_LOCATION_LENGTH = 150;
    public static final int MAX_NORMALIZED_SKILL_LENGTH = 120;
    public static final int MAX_SKILL_NAME_LENGTH = 100;
    public static final int MAX_CATEGORY_LENGTH = 100;

    public UserAnalyticsSummaryEntity toNewSummary(Long userId) {
        UserAnalyticsSummaryEntity summary = new UserAnalyticsSummaryEntity();
        summary.setUserId(userId);
        summary.setTotalJobsDetected(0);
        summary.setTotalSavedJobs(0);
        summary.setTotalJobComparisons(0);
        summary.setTotalApplicationSelected(0);
        summary.setTotalApplicationSubmitted(0);
        return summary;
    }

    public ProcessedKafkaEventEntity toProcessedEvent(String eventId, String topic) {
        ProcessedKafkaEventEntity entity = new ProcessedKafkaEventEntity();
        entity.setEventId(truncate(eventId.trim(), MAX_EVENT_ID_LENGTH));
        entity.setTopic(truncate(topic != null ? topic.trim() : "unknown", MAX_TOPIC_LENGTH));
        entity.setProcessedAt(LocalDateTime.now());
        return entity;
    }

    public void applyJobMetadata(
            AnalyticsJobMetadataEntity metadata,
            Long jobPostingId,
            ExtractedJobPostingDTO extractedJob
    ) {
        metadata.setJobPostingId(jobPostingId);
        metadata.setTitle(resolveText(extractedJob.getTitle(), "Untitled Job Posting", MAX_TITLE_LENGTH));
        metadata.setCompanyName(normalizeText(extractedJob.getCompanyName(), MAX_COMPANY_LENGTH));
        metadata.setLocation(normalizeText(extractedJob.getLocation(), MAX_LOCATION_LENGTH));
        metadata.setWorkMode(extractedJob.getWorkMode() != null ? extractedJob.getWorkMode() : WorkMode.UNSPECIFIED);
        metadata.setEmploymentType(extractedJob.getEmploymentType());
    }

    public UserCompanyStatsEntity toNewCompanyStat(UserAnalyticsSummaryEntity summary, String companyName) {
        UserCompanyStatsEntity entity = new UserCompanyStatsEntity();
        entity.setUserSummary(summary);
        entity.setCompanyName(normalizeText(companyName, MAX_COMPANY_LENGTH));
        entity.setJobCount(0);
        entity.setAppliedCount(0);
        return entity;
    }

    public UserLocationStatsEntity toNewLocationStat(UserAnalyticsSummaryEntity summary, String location) {
        UserLocationStatsEntity entity = new UserLocationStatsEntity();
        entity.setUserSummary(summary);
        entity.setLocation(normalizeText(location, MAX_LOCATION_LENGTH));
        entity.setJobCount(0);
        return entity;
    }

    public UserRequestedSkillStatsEntity toNewRequestedSkillStat(
            UserAnalyticsSummaryEntity summary,
            String normalizedSkill,
            String skillName,
            String category
    ) {
        UserRequestedSkillStatsEntity entity = new UserRequestedSkillStatsEntity();
        entity.setUserSummary(summary);
        entity.setNormalizedSkill(normalizedSkill);
        entity.setSkillName(resolveText(skillName, normalizedSkill, MAX_SKILL_NAME_LENGTH));
        entity.setCategory(normalizeText(category, MAX_CATEGORY_LENGTH));
        entity.setRequestCount(0);
        entity.setRequiredCount(0);
        entity.setPreferredCount(0);
        return entity;
    }

    public UserMissingSkillStatsEntity toNewMissingSkillStat(
            UserAnalyticsSummaryEntity summary,
            String normalizedSkill,
            String skillName,
            String category
    ) {
        UserMissingSkillStatsEntity entity = new UserMissingSkillStatsEntity();
        entity.setUserSummary(summary);
        entity.setNormalizedSkill(normalizedSkill);
        entity.setSkillName(resolveText(skillName, normalizedSkill, MAX_SKILL_NAME_LENGTH));
        entity.setCategory(normalizeText(category, MAX_CATEGORY_LENGTH));
        entity.setMissingCount(0);
        entity.setHighImportanceCount(0);
        return entity;
    }

    public UserRecentActivitiesEntity toRecentActivity(
            UserAnalyticsSummaryEntity summary,
            ActivityType activityType,
            String title,
            String companyName,
            String description,
            ActivityReferenceType referenceType,
            Long referenceId,
            LocalDateTime occurredAt
    ) {
        UserRecentActivitiesEntity activity = new UserRecentActivitiesEntity();
        activity.setUserSummary(summary);
        activity.setActivityType(activityType);
        activity.setTitle(resolveText(title, activityType.name(), MAX_TITLE_LENGTH));
        activity.setCompanyName(normalizeText(companyName, MAX_COMPANY_LENGTH));
        activity.setDescription(description);
        activity.setReferenceType(referenceType);
        activity.setReferenceId(referenceId);
        activity.setOccurredAt(occurredAt != null ? occurredAt : LocalDateTime.now());
        return activity;
    }

    public List<ComparisonSkillMatchDTO> extractSkillMatches(Map<String, Object> comparisonReport) {
        if (comparisonReport == null || comparisonReport.isEmpty()) {
            return List.of();
        }

        Object rawMatches = comparisonReport.get("skillMatches");
        if (!(rawMatches instanceof List<?> rawList)) {
            return List.of();
        }

        List<ComparisonSkillMatchDTO> matches = new ArrayList<>();
        for (Object item : rawList) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            matches.add(ComparisonSkillMatchDTO.builder()
                    .skill(readString(map, "skill"))
                    .normalizedSkill(readString(map, "normalizedSkill"))
                    .status(ComparisonSkillStatus.valueOf(readString(map, "status")))
                    .importance(ComparisonSkillImportance.valueOf(readString(map, "importance")))
                    .evidence(readString(map, "evidence"))
                    .suggestion(readString(map, "suggestion"))
                    .build());
        }
        return matches;
    }

    public ComparisonSkillStatus parseComparisonSkillStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return null;
        }
        try {
            return ComparisonSkillStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public ComparisonSkillImportance parseComparisonSkillImportance(String rawImportance) {
        if (rawImportance == null || rawImportance.isBlank()) {
            return ComparisonSkillImportance.UNSPECIFIED;
        }
        try {
            return ComparisonSkillImportance.valueOf(rawImportance.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return ComparisonSkillImportance.UNSPECIFIED;
        }
    }

    public String normalizeSkillKey(String preferredSlug, String fallbackName) {
        String candidate = (preferredSlug != null && !preferredSlug.isBlank()) ? preferredSlug : fallbackName;
        if (candidate == null || candidate.isBlank()) {
            return null;
        }

        String normalized = candidate.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\s_]+", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("^-+|-+$", "");

        if (normalized.isBlank()) {
            return null;
        }
        return truncate(normalized, MAX_NORMALIZED_SKILL_LENGTH);
    }

    public String normalizeText(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return truncate(trimmed, maxLength);
    }

    public String resolveText(String value, String fallback, int maxLength) {
        String normalized = normalizeText(value, maxLength);
        if (normalized != null) {
            return normalized;
        }
        return truncate(fallback, maxLength);
    }

    public LocalDateTime parseUtcOrFallback(String primaryIso, String envelopeIso) {
        LocalDateTime parsedPrimary = tryParseDateTime(primaryIso);
        if (parsedPrimary != null) {
            return parsedPrimary;
        }
        LocalDateTime parsedEnvelope = tryParseDateTime(envelopeIso);
        return parsedEnvelope != null ? parsedEnvelope : LocalDateTime.now();
    }

    private LocalDateTime tryParseDateTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return LocalDateTime.ofInstant(Instant.parse(trimmed), ZoneId.systemDefault());
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(trimmed);
            } catch (DateTimeParseException ignoredAgain) {
                return null;
            }
        }
    }

    private String readString(Map<?, ?> map, String key) {
        Object value = map.get(key);
        return value != null ? String.valueOf(value) : null;
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}