package com.applyflow.job_service.kafka.consumer;

import com.applyflow.job_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonRequestedEnvelope;
import com.applyflow.job_service.services.JobComparisonService;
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
public class JobComparisonConsumer {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final JobComparisonService jobComparisonService;

    @KafkaListener(
            topics = "${app.kafka.topics.job-comparison-requested}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "jobComparisonRequestedKafkaListenerContainerFactory"
    )
    public void onComparisonRequested(
            @Payload JobComparisonRequestedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.info("Received JobComparisonRequestedEvent [topic={}, key={}, eventId={}, comparisonId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getComparisonId() : null);

        handleEnvelope(envelope, topic, acknowledgment, jobComparisonService::processComparisonRequested);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.job-comparison-completed}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "jobComparisonCompletedKafkaListenerContainerFactory"
    )
    public void onComparisonCompleted(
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

        handleEnvelope(envelope, topic, acknowledgment, jobComparisonService::processComparisonResult);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.job-comparison-failed}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "jobComparisonFailedKafkaListenerContainerFactory"
    )
    public void onComparisonFailed(
            @Payload JobComparisonFailedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            Acknowledgment acknowledgment
    ) {
        log.warn("Received JobComparisonFailedEvent [topic={}, key={}, eventId={}, comparisonId={}]",
                topic,
                key,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getComparisonId() : null);

        handleEnvelope(envelope, topic, acknowledgment, jobComparisonService::processComparisonFailure);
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