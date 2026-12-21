package com.applyflow.analytics_service.services.impl;

import com.applyflow.analytics_service.dtos.events.ApplicationSelectedEventDTO;
import com.applyflow.analytics_service.dtos.events.ApplicationSubmittedEventDTO;
import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSelectedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSubmittedEnvelope;
import com.applyflow.analytics_service.entities.AnalyticsJobMetadataEntity;
import com.applyflow.analytics_service.entities.UserAnalyticsSummaryEntity;
import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import com.applyflow.analytics_service.enums.ActivityReferenceType;
import com.applyflow.analytics_service.enums.ActivityType;
import com.applyflow.analytics_service.mappers.AnalyticsEventMapper;
import com.applyflow.analytics_service.repositories.AnalyticsJobMetadataRepository;
import com.applyflow.analytics_service.repositories.ProcessedKafkaEventRepository;
import com.applyflow.analytics_service.repositories.UserAnalyticsSummaryRepository;
import com.applyflow.analytics_service.repositories.UserCompanyStatsRepository;
import com.applyflow.analytics_service.repositories.UserRecentActivitiesRepository;
import com.applyflow.analytics_service.services.ApplicationAnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApplicationAnalyticsServiceImpl implements ApplicationAnalyticsService {

    private final ProcessedKafkaEventRepository processedKafkaEventRepository;
    private final UserAnalyticsSummaryRepository summaryRepository;
    private final AnalyticsJobMetadataRepository jobMetadataRepository;
    private final UserCompanyStatsRepository companyStatsRepository;
    private final UserRecentActivitiesRepository recentActivitiesRepository;
    private final AnalyticsEventMapper eventMapper;

    @Override
    @Transactional
    public void handleApplicationSelected(ApplicationSelectedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid application selected envelope on topic: " + topic);
        }
        if (isDuplicateEvent(envelope.getEventId(), topic)) {
            return;
        }

        ApplicationSelectedEventDTO event = envelope.getData();
        if (event.getUserId() == null) {
            throw new IllegalArgumentException("userId is required for application selected event: " + envelope.getEventId());
        }

        UserAnalyticsSummaryEntity summary = getOrCreateSummary(event.getUserId());
        summary.setTotalApplicationSelected(summary.getTotalApplicationSelected() + 1);
        summaryRepository.save(summary);

        Optional<AnalyticsJobMetadataEntity> metadataOpt = event.getJobPostingId() != null
                ? jobMetadataRepository.findById(event.getJobPostingId())
                : Optional.empty();

        String title = eventMapper.resolveText(
                event.getJobTitle(),
                metadataOpt.map(AnalyticsJobMetadataEntity::getTitle).orElse("Application resume selected"),
                AnalyticsEventMapper.MAX_TITLE_LENGTH
        );
        String companyName = eventMapper.normalizeText(
                event.getCompanyName() != null && !event.getCompanyName().isBlank()
                        ? event.getCompanyName()
                        : metadataOpt.map(AnalyticsJobMetadataEntity::getCompanyName).orElse(null),
                AnalyticsEventMapper.MAX_COMPANY_LENGTH
        );

        String description = event.getSelectedResumeName() != null && !event.getSelectedResumeName().isBlank()
                ? "Selected resume \"" + event.getSelectedResumeName().trim() + "\" for application"
                : "Updated selected resume for application";

        Long referenceId = event.getApplicationId() != null ? event.getApplicationId() : event.getJobPostingId();
        LocalDateTime occurredAt = eventMapper.parseUtcOrFallback(event.getSelectedAt(), envelope.getTimestamp());

        // ActivityType has no APPLICATION_SELECTED value, so record under APPLICATION_STATUS_UPDATED
        recentActivitiesRepository.save(eventMapper.toRecentActivity(
                summary,
                ActivityType.APPLICATION_STATUS_UPDATED,
                title,
                companyName,
                description,
                ActivityReferenceType.APPLICATION,
                referenceId,
                occurredAt
        ));

        markEventProcessed(envelope.getEventId(), topic);
        log.info("Recorded application selected analytics [userId={}, applicationId={}, eventId={}]",
                event.getUserId(), event.getApplicationId(), envelope.getEventId());
    }

    @Override
    @Transactional
    public void handleApplicationSubmitted(ApplicationSubmittedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid application submitted envelope on topic: " + topic);
        }
        if (isDuplicateEvent(envelope.getEventId(), topic)) {
            return;
        }

        ApplicationSubmittedEventDTO event = envelope.getData();
        if (event.getUserId() == null) {
            throw new IllegalArgumentException("userId is required for application submitted event: " + envelope.getEventId());
        }

        UserAnalyticsSummaryEntity summary = getOrCreateSummary(event.getUserId());
        summary.setTotalApplicationSubmitted(summary.getTotalApplicationSubmitted() + 1);
        summaryRepository.save(summary);

        Optional<AnalyticsJobMetadataEntity> metadataOpt = event.getJobPostingId() != null
                ? jobMetadataRepository.findById(event.getJobPostingId())
                : Optional.empty();

        String title = eventMapper.resolveText(
                event.getJobTitle(),
                metadataOpt.map(AnalyticsJobMetadataEntity::getTitle).orElse("Job application submitted"),
                AnalyticsEventMapper.MAX_TITLE_LENGTH
        );
        String companyName = eventMapper.normalizeText(
                event.getCompanyName() != null && !event.getCompanyName().isBlank()
                        ? event.getCompanyName()
                        : metadataOpt.map(AnalyticsJobMetadataEntity::getCompanyName).orElse(null),
                AnalyticsEventMapper.MAX_COMPANY_LENGTH
        );

        if (companyName != null) {
            UserCompanyStatsEntity companyStat = companyStatsRepository
                    .findByUserSummaryUserIdAndCompanyName(event.getUserId(), companyName)
                    .orElseGet(() -> eventMapper.toNewCompanyStat(summary, companyName));
            companyStat.setAppliedCount(companyStat.getAppliedCount() + 1);
            companyStatsRepository.save(companyStat);
        }

        String description = buildSubmittedDescription(event);
        Long referenceId = event.getApplicationId() != null ? event.getApplicationId() : event.getJobPostingId();
        LocalDateTime occurredAt = eventMapper.parseUtcOrFallback(event.getAppliedAt(), envelope.getTimestamp());

        recentActivitiesRepository.save(eventMapper.toRecentActivity(
                summary,
                ActivityType.APPLICATION_SUBMITTED,
                title,
                companyName,
                description,
                ActivityReferenceType.APPLICATION,
                referenceId,
                occurredAt
        ));

        markEventProcessed(envelope.getEventId(), topic);
        log.info("Recorded application submitted analytics [userId={}, applicationId={}, company={}, eventId={}]",
                event.getUserId(), event.getApplicationId(), companyName, envelope.getEventId());
    }

    private String buildSubmittedDescription(ApplicationSubmittedEventDTO event) {
        StringBuilder sb = new StringBuilder("Submitted application");
        if (event.getSelectedResumeName() != null && !event.getSelectedResumeName().isBlank()) {
            sb.append(" using resume \"").append(event.getSelectedResumeName().trim()).append("\"");
        }
        if (event.getStatus() != null && !event.getStatus().isBlank()) {
            sb.append(" (status: ").append(event.getStatus().trim()).append(")");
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