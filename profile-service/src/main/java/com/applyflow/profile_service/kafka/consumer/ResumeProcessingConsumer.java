package com.applyflow.profile_service.kafka.consumer;

import com.applyflow.profile_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.profile_service.dtos.events.ResumeExtractionCompletedEnvelope;
import com.applyflow.profile_service.dtos.events.ResumeExtractionFailedEnvelope;
import com.applyflow.profile_service.dtos.events.ResumeExtractionStartedEnvelope;
import com.applyflow.profile_service.entities.ProcessedKafkaEventEntity;
import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.repositories.ProcessedKafkaEventRepository;
import com.applyflow.profile_service.services.ProfileExtractionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.function.BiConsumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class ResumeProcessingConsumer {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final ProfileExtractionService profileExtractionService;
    private final ProcessedKafkaEventRepository processedKafkaEventRepository;
    private final TransactionTemplate transactionTemplate;

    @KafkaListener(
            topics = "${app.kafka.topics.resume-processing-started}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "resumeStartedKafkaListenerContainerFactory"
    )
    public void onExtractionStarted(
            ConsumerRecord<String, ResumeExtractionStartedEnvelope> record,
            Acknowledgment acknowledgment
    ) {
        handleEvent(record, acknowledgment, profileExtractionService::processExtractionStarted);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.resume-processing-completed}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "resumeCompletedKafkaListenerContainerFactory"
    )
    public void onExtractionCompleted(
            ConsumerRecord<String, ResumeExtractionCompletedEnvelope> record,
            Acknowledgment acknowledgment
    ) {
        handleEvent(record, acknowledgment, profileExtractionService::processExtractionResult);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.resume-processing-failed}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "resumeFailedKafkaListenerContainerFactory"
    )
    public void onExtractionFailed(
            ConsumerRecord<String, ResumeExtractionFailedEnvelope> record,
            Acknowledgment acknowledgment
    ) {
        handleEvent(record, acknowledgment, profileExtractionService::processExtractionFailure);
    }

    private <T, E extends DomainEventEnvelopeDTO<T>> void handleEvent(
            ConsumerRecord<String, E> record,
            Acknowledgment acknowledgment,
            BiConsumer<T, String> processor
    ) {
        E envelope = record.value();
        if (envelope == null || envelope.getData() == null) {
            throw new BadRequestException("Received empty Kafka event envelope on topic=" + record.topic());
        }

        String correlationId = envelope.getCorrelationId();
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CORRELATION_ID_MDC_KEY, correlationId);
        }

        try {
            String eventId = envelope.getEventId();
            String topic = record.topic();

            transactionTemplate.executeWithoutResult(status -> {
                if (eventId != null && !eventId.isBlank() && processedKafkaEventRepository.existsById(eventId)) {
                    log.info("Skipping duplicate Kafka event eventId={} topic={} partition={} offset={}",
                            eventId, topic, record.partition(), record.offset());
                    return;
                }

                processor.accept(envelope.getData(), topic);

                if (eventId != null && !eventId.isBlank()) {
                    processedKafkaEventRepository.save(
                            new ProcessedKafkaEventEntity(eventId, topic, LocalDateTime.now())
                    );
                }
            });

            acknowledgment.acknowledge();
            log.debug("Acknowledged Kafka event eventId={} topic={} partition={} offset={}",
                    envelope.getEventId(), record.topic(), record.partition(), record.offset());
        } finally {
            MDC.remove(CORRELATION_ID_MDC_KEY);
        }
    }
}