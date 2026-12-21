package com.applyflow.analytics_service.consumer;

import com.applyflow.analytics_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.analytics_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionRequestedEnvelope;
import com.applyflow.analytics_service.services.JobAnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.function.BiConsumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobAnalyticsConsumer {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final JobAnalyticsService jobAnalyticsService;

    @KafkaListener(
            topics = "${app.kafka.topics.job-extraction-requested}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "jobExtractionRequestedKafkaListenerContainerFactory"
    )
    public void onJobExtractionRequested(
            @Payload JobExtractionRequestedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.info("Received JobExtractionRequestedEvent [topic={}, key={}, eventId={}, jobPostingId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getJobPostingId() : null);

        handleEnvelope(envelope, topic, acknowledgment, jobAnalyticsService::handleJobExtractionRequested);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.job-extraction-completed}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "jobExtractionCompletedKafkaListenerContainerFactory"
    )
    public void onJobExtractionCompleted(
            @Payload JobExtractionCompletedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.info("Received JobExtractionCompletedEvent [topic={}, key={}, eventId={}, jobPostingId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getJobPostingId() : null);

        handleEnvelope(envelope, topic, acknowledgment, jobAnalyticsService::handleJobExtractionCompleted);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.job-comparison-completed}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "jobComparisonCompletedKafkaListenerContainerFactory"
    )
    public void onJobComparisonCompleted(
            @Payload JobComparisonCompletedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.info("Received JobComparisonCompletedEvent [topic={}, key={}, eventId={}, comparisonId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getComparisonId() : null);

        handleEnvelope(envelope, topic, acknowledgment, jobAnalyticsService::handleJobComparisonCompleted);
    }

    private <T, E extends DomainEventEnvelopeDTO<T>> void handleEnvelope(
            E envelope,
            String topic,
            Acknowledgment acknowledgment,
            BiConsumer<E, String> processor
    ) {
        if (envelope == null || envelope.getData() == null) {
            throw new IllegalArgumentException("Received empty Kafka event envelope on topic: " + topic);
        }

        String correlationId = envelope.getCorrelationId();
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CORRELATION_ID_MDC_KEY, correlationId);
        }

        try {
            processor.accept(envelope, topic);
            acknowledgment.acknowledge();
        } finally {
            MDC.remove(CORRELATION_ID_MDC_KEY);
        }
    }
}