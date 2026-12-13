package com.applyflow.profile_service.kafka.producer;

import com.applyflow.profile_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.profile_service.dtos.events.ResumeExtractionRequestedEventDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ResumeProcessingProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.kafka.topics.resume-processing-requested}")
    private String resumeExtractionRequestedTopic;

    public void sendExtractionRequested(ResumeExtractionRequestedEventDTO payload, String correlationId) {
        String key = String.valueOf(payload.getUserId());
        DomainEventEnvelopeDTO<ResumeExtractionRequestedEventDTO> envelope =
                DomainEventEnvelopeDTO.of(resumeExtractionRequestedTopic, correlationId, payload);

        kafkaTemplate.send(resumeExtractionRequestedTopic, key, envelope)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error(
                                "Failed to publish Kafka event type={} eventId={} userId={} resumeId={} topic={}: {}",
                                envelope.getEventType(),
                                envelope.getEventId(),
                                payload.getUserId(),
                                payload.getResumeId(),
                                resumeExtractionRequestedTopic,
                                ex.getMessage(),
                                ex
                        );
                    } else {
                        log.info(
                                "Published Kafka event type={} eventId={} userId={} resumeId={} topic={} partition={} offset={}",
                                envelope.getEventType(),
                                envelope.getEventId(),
                                payload.getUserId(),
                                payload.getResumeId(),
                                resumeExtractionRequestedTopic,
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset()
                        );
                    }
                });
    }
}