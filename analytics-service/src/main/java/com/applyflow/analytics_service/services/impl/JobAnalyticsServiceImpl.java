package com.applyflow.analytics_service.services.impl;

import com.applyflow.analytics_service.dtos.events.JobComparisonCompletedEventDTO;
import com.applyflow.analytics_service.dtos.events.JobExtractionCompletedEventDTO;
import com.applyflow.analytics_service.dtos.events.JobExtractionRequestedEventDTO;
import com.applyflow.analytics_service.dtos.events.dependents.ComparisonSkillMatchDTO;
import com.applyflow.analytics_service.dtos.events.dependents.ExtractedJobPostingDTO;
import com.applyflow.analytics_service.dtos.events.dependents.ExtractedJobSkillDTO;
import com.applyflow.analytics_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionRequestedEnvelope;
import com.applyflow.analytics_service.entities.AnalyticsJobMetadataEntity;
import com.applyflow.analytics_service.entities.UserAnalyticsSummaryEntity;
import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import com.applyflow.analytics_service.entities.UserLocationStatsEntity;
import com.applyflow.analytics_service.entities.UserMissingSkillStatsEntity;
import com.applyflow.analytics_service.entities.UserRequestedSkillStatsEntity;
import com.applyflow.analytics_service.enums.ActivityReferenceType;
import com.applyflow.analytics_service.enums.ActivityType;
import com.applyflow.analytics_service.enums.ComparisonSkillImportance;
import com.applyflow.analytics_service.enums.ComparisonSkillStatus;
import com.applyflow.analytics_service.mappers.AnalyticsEventMapper;
import com.applyflow.analytics_service.repositories.AnalyticsJobMetadataRepository;
import com.applyflow.analytics_service.repositories.ProcessedKafkaEventRepository;
import com.applyflow.analytics_service.repositories.UserAnalyticsSummaryRepository;
import com.applyflow.analytics_service.repositories.UserCompanyStatsRepository;
import com.applyflow.analytics_service.repositories.UserLocationStatsRepository;
import com.applyflow.analytics_service.repositories.UserMissingSkillStatsRepository;
import com.applyflow.analytics_service.repositories.UserRecentActivitiesRepository;
import com.applyflow.analytics_service.repositories.UserRequestedSkillStatsRepository;
import com.applyflow.analytics_service.services.JobAnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobAnalyticsServiceImpl implements JobAnalyticsService {

    private final ProcessedKafkaEventRepository processedKafkaEventRepository;
    private final UserAnalyticsSummaryRepository summaryRepository;
    private final AnalyticsJobMetadataRepository jobMetadataRepository;
    private final UserCompanyStatsRepository companyStatsRepository;
    private final UserLocationStatsRepository locationStatsRepository;
    private final UserMissingSkillStatsRepository missingSkillStatsRepository;
    private final UserRequestedSkillStatsRepository requestedSkillStatsRepository;
    private final UserRecentActivitiesRepository recentActivitiesRepository;
    private final AnalyticsEventMapper eventMapper;

    @Override
    @Transactional
    public void handleJobExtractionRequested(JobExtractionRequestedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid job extraction requested envelope on topic: " + topic);
        }
        if (isDuplicateEvent(envelope.getEventId(), topic)) {
            return;
        }

        JobExtractionRequestedEventDTO event = envelope.getData();
        if (event.getUserId() == null) {
            throw new IllegalArgumentException("userId is required for job extraction requested event: " + envelope.getEventId());
        }

        UserAnalyticsSummaryEntity summary = getOrCreateSummary(event.getUserId());
        summary.setTotalJobsDetected(summary.getTotalJobsDetected() + 1);
        summary.setTotalSavedJobs(summary.getTotalSavedJobs() + 1);
        summaryRepository.save(summary);

        String sourceLabel = eventMapper.resolveText(
                event.getSourceDomain(),
                eventMapper.resolveText(event.getPageUrl(), "Job posting detected", AnalyticsEventMapper.MAX_TITLE_LENGTH),
                AnalyticsEventMapper.MAX_TITLE_LENGTH
        );
        String description = event.getSourceDomain() != null && !event.getSourceDomain().isBlank()
                ? "Detected job posting from " + event.getSourceDomain().trim()
                : "Detected a new job posting for extraction";

        LocalDateTime occurredAt = eventMapper.parseUtcOrFallback(null, envelope.getTimestamp());
        recentActivitiesRepository.save(eventMapper.toRecentActivity(
                summary,
                ActivityType.JOB_DETECTED,
                sourceLabel,
                null,
                description,
                ActivityReferenceType.JOB_POSTING,
                event.getJobPostingId(),
                occurredAt
        ));

        markEventProcessed(envelope.getEventId(), topic);
        log.info("Recorded job extraction requested analytics [userId={}, jobPostingId={}, eventId={}]",
                event.getUserId(), event.getJobPostingId(), envelope.getEventId());
    }

    @Override
    @Transactional
    public void handleJobExtractionCompleted(JobExtractionCompletedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid job extraction completed envelope on topic: " + topic);
        }
        if (isDuplicateEvent(envelope.getEventId(), topic)) {
            return;
        }

        JobExtractionCompletedEventDTO event = envelope.getData();
        ExtractedJobPostingDTO extractedJob = event.getExtractedJob();
        if (extractedJob == null) {
            log.warn("Skipping job extraction completed event without extractedJob [eventId={}, jobPostingId={}]",
                    envelope.getEventId(), event.getJobPostingId());
            markEventProcessed(envelope.getEventId(), topic);
            return;
        }

        if (event.getJobPostingId() != null) {
            AnalyticsJobMetadataEntity metadata = jobMetadataRepository.findById(event.getJobPostingId())
                    .orElseGet(AnalyticsJobMetadataEntity::new);
            eventMapper.applyJobMetadata(metadata, event.getJobPostingId(), extractedJob);
            jobMetadataRepository.save(metadata);
        }

        if (event.getUserId() == null) {
            log.warn("Missing userId on job extraction completed event; updated job metadata only [eventId={}, jobPostingId={}]",
                    envelope.getEventId(), event.getJobPostingId());
            markEventProcessed(envelope.getEventId(), topic);
            return;
        }

        UserAnalyticsSummaryEntity summary = getOrCreateSummary(event.getUserId());

        String companyName = eventMapper.normalizeText(extractedJob.getCompanyName(), AnalyticsEventMapper.MAX_COMPANY_LENGTH);
        if (companyName != null) {
            UserCompanyStatsEntity companyStat = companyStatsRepository
                    .findByUserSummaryUserIdAndCompanyName(event.getUserId(), companyName)
                    .orElseGet(() -> eventMapper.toNewCompanyStat(summary, companyName));
            companyStat.setJobCount(companyStat.getJobCount() + 1);
            companyStatsRepository.save(companyStat);
        }

        String location = eventMapper.normalizeText(extractedJob.getLocation(), AnalyticsEventMapper.MAX_LOCATION_LENGTH);
        if (location != null) {
            UserLocationStatsEntity locationStat = locationStatsRepository
                    .findByUserSummaryUserIdAndLocation(event.getUserId(), location)
                    .orElseGet(() -> eventMapper.toNewLocationStat(summary, location));
            locationStat.setJobCount(locationStat.getJobCount() + 1);
            locationStatsRepository.save(locationStat);
        }

        updateRequestedSkills(summary, extractedJob.getSkills());

        markEventProcessed(envelope.getEventId(), topic);
        log.info("Recorded job extraction completed analytics [userId={}, jobPostingId={}, skills={}, eventId={}]",
                event.getUserId(),
                event.getJobPostingId(),
                extractedJob.getSkills() != null ? extractedJob.getSkills().size() : 0,
                envelope.getEventId());
    }

    @Override
    @Transactional
    public void handleJobComparisonCompleted(JobComparisonCompletedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid job comparison completed envelope on topic: " + topic);
        }
        if (isDuplicateEvent(envelope.getEventId(), topic)) {
            return;
        }

        JobComparisonCompletedEventDTO event = envelope.getData();
        if (event.getUserId() == null) {
            throw new IllegalArgumentException("userId is required for job comparison completed event: " + envelope.getEventId());
        }

        UserAnalyticsSummaryEntity summary = getOrCreateSummary(event.getUserId());
        summary.setTotalJobComparisons(summary.getTotalJobComparisons() + 1);
        summaryRepository.save(summary);

        updateMissingSkills(summary, eventMapper.extractSkillMatches(event.getComparisonReport()));

        Optional<AnalyticsJobMetadataEntity> metadataOpt = event.getJobPostingId() != null
                ? jobMetadataRepository.findById(event.getJobPostingId())
                : Optional.empty();

        String title = metadataOpt
                .map(AnalyticsJobMetadataEntity::getTitle)
                .orElse("Resume compared with job posting");
        String companyName = metadataOpt
                .map(AnalyticsJobMetadataEntity::getCompanyName)
                .orElse(null);

        String description = buildComparisonDescription(event);
        Long referenceId = event.getComparisonId() != null ? event.getComparisonId() : event.getJobPostingId();
        LocalDateTime occurredAt = eventMapper.parseUtcOrFallback(null, envelope.getTimestamp());

        recentActivitiesRepository.save(eventMapper.toRecentActivity(
                summary,
                ActivityType.JOB_COMPARED,
                title,
                companyName,
                description,
                ActivityReferenceType.COMPARISON,
                referenceId,
                occurredAt
        ));

        markEventProcessed(envelope.getEventId(), topic);
        log.info("Recorded job comparison completed analytics [userId={}, comparisonId={}, jobPostingId={}, eventId={}]",
                event.getUserId(), event.getComparisonId(), event.getJobPostingId(), envelope.getEventId());
    }

    private void updateRequestedSkills(UserAnalyticsSummaryEntity summary, List<ExtractedJobSkillDTO> skills) {
        if (skills == null || skills.isEmpty()) {
            return;
        }

        Set<String> seenNormalizedSkills = new HashSet<>();
        for (ExtractedJobSkillDTO skill : skills) {
            if (skill == null) {
                continue;
            }

            String normalizedSkill = eventMapper.normalizeSkillKey(skill.getSlug(), skill.getName());
            if (normalizedSkill == null || !seenNormalizedSkills.add(normalizedSkill)) {
                continue;
            }

            String skillName = eventMapper.resolveText(skill.getName(), normalizedSkill, AnalyticsEventMapper.MAX_SKILL_NAME_LENGTH);
            String category = eventMapper.normalizeText(skill.getSkillType(), AnalyticsEventMapper.MAX_CATEGORY_LENGTH);

            UserRequestedSkillStatsEntity stat = requestedSkillStatsRepository
                    .findByUserSummaryUserIdAndNormalizedSkill(summary.getUserId(), normalizedSkill)
                    .orElseGet(() -> eventMapper.toNewRequestedSkillStat(summary, normalizedSkill, skillName, category));

            if (stat.getCategory() == null && category != null) {
                stat.setCategory(category);
            }

            stat.setRequestCount(stat.getRequestCount() + 1);
            ComparisonSkillImportance importance = eventMapper.parseComparisonSkillImportance(skill.getSkillImportance());
            if (importance == ComparisonSkillImportance.REQUIRED) {
                stat.setRequiredCount(stat.getRequiredCount() + 1);
            } else if (importance == ComparisonSkillImportance.PREFERRED) {
                stat.setPreferredCount(stat.getPreferredCount() + 1);
            }

            requestedSkillStatsRepository.save(stat);
        }
    }

    private void updateMissingSkills(UserAnalyticsSummaryEntity summary, List<ComparisonSkillMatchDTO> skillMatches) {
        if (skillMatches == null || skillMatches.isEmpty()) {
            return;
        }

        Set<String> seenMissingSkills = new HashSet<>();
        for (ComparisonSkillMatchDTO match : skillMatches) {
            if (match == null) {
                continue;
            }

            ComparisonSkillStatus status = match.getStatus();
            if (status != ComparisonSkillStatus.MISSING) {
                continue;
            }

            String normalizedSkill = eventMapper.normalizeSkillKey(match.getNormalizedSkill(), match.getSkill());
            if (normalizedSkill == null || !seenMissingSkills.add(normalizedSkill)) {
                continue;
            }

            String skillName = eventMapper.resolveText(match.getSkill(), normalizedSkill, AnalyticsEventMapper.MAX_SKILL_NAME_LENGTH);

            UserMissingSkillStatsEntity stat = missingSkillStatsRepository
                    .findByUserSummaryUserIdAndNormalizedSkill(summary.getUserId(), normalizedSkill)
                    .orElseGet(() -> {
                        String category = requestedSkillStatsRepository
                                .findByUserSummaryUserIdAndNormalizedSkill(summary.getUserId(), normalizedSkill)
                                .map(UserRequestedSkillStatsEntity::getCategory)
                                .orElse(null);
                        return eventMapper.toNewMissingSkillStat(summary, normalizedSkill, skillName, category);
                    });

            stat.setMissingCount(stat.getMissingCount() + 1);
            ComparisonSkillImportance importance = match.getImportance();
            if (importance == ComparisonSkillImportance.REQUIRED) {
                stat.setHighImportanceCount(stat.getHighImportanceCount() + 1);
            }

            missingSkillStatsRepository.save(stat);
        }
    }

    private String buildComparisonDescription(JobComparisonCompletedEventDTO event) {
        StringBuilder sb = new StringBuilder();
        if (event.getMatchPercentage() != null) {
            sb.append("Match score: ").append(event.getMatchPercentage().stripTrailingZeros().toPlainString()).append("%");
        } else {
            sb.append("Resume-job comparison completed");
        }

        if (event.getMatchSkillCount() != null || event.getMissingSkillCount() != null) {
            long matched = event.getMatchSkillCount() != null ? event.getMatchSkillCount() : 0L;
            long missing = event.getMissingSkillCount() != null ? event.getMissingSkillCount() : 0L;
            sb.append(" (").append(matched).append(" matched, ").append(missing).append(" missing)");
        }
        return sb.toString();
    }

    private UserAnalyticsSummaryEntity getOrCreateSummary(Long userId) {
        return summaryRepository.findById(userId)
                .orElseGet(() -> summaryRepository.saveAndFlush(eventMapper.toNewSummary(userId)));
    }

    private boolean isDuplicateEvent(String eventId, String topic) {
        if (eventId != null && !eventId.isBlank() && processedKafkaEventRepository.existsById(eventId.trim())) {
            log.info("Skipping duplicate Kafka event [eventId={}, topic={}]", eventId, topic);
            return true;
        }
        return false;
    }

    private void markEventProcessed(String eventId, String topic) {
        if (eventId != null && !eventId.isBlank()) {
            processedKafkaEventRepository.saveAndFlush(eventMapper.toProcessedEvent(eventId, topic));
        }
    }
}