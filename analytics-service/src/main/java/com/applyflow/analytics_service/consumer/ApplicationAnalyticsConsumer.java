package com.applyflow.analytics_service.consumer;

import com.applyflow.analytics_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSelectedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSubmittedEnvelope;
import com.applyflow.analytics_service.services.ApplicationAnalyticsService;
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
public class ApplicationAnalyticsConsumer {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final ApplicationAnalyticsService applicationAnalyticsService;

    @KafkaListener(
            topics = "${app.kafka.topics.application-selected}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "applicationSelectedKafkaListenerContainerFactory"
    )
    public void onApplicationSelected(
            @Payload ApplicationSelectedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.info("Received ApplicationSelectedEvent [topic={}, key={}, eventId={}, applicationId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getApplicationId() : null);

        handleEnvelope(envelope, topic, acknowledgment, applicationAnalyticsService::handleApplicationSelected);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.application-submitted}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "applicationSubmittedKafkaListenerContainerFactory"
    )
    public void onApplicationSubmitted(
            @Payload ApplicationSubmittedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.info("Received ApplicationSubmittedEvent [topic={}, key={}, eventId={}, applicationId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getApplicationId() : null);

        handleEnvelope(envelope, topic, acknowledgment, applicationAnalyticsService::handleApplicationSubmitted);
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