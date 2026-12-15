package com.applyflow.job_service.kafka.producer;

import com.applyflow.job_service.dtos.events.ApplicationSelectedEventDTO;
import com.applyflow.job_service.dtos.events.ApplicationSubmittedEventDTO;
import com.applyflow.job_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.job_service.dtos.events.JobComparisonRequestedEventDTO;
import com.applyflow.job_service.dtos.events.JobExtractionRequestedEventDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobEventPublisher {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.kafka.topics.job-extraction-requested}")
    private String jobExtractionRequestedTopic;

    @Value("${app.kafka.topics.job-comparison-requested}")
    private String jobComparisonRequestedTopic;

    @Value("${app.kafka.topics.application-selected}")
    private String applicationSelectedTopic;

    @Value("${app.kafka.topics.application-submitted}")
    private String applicationSubmittedTopic;

    public void publishJobExtractionRequested(JobExtractionRequestedEventDTO payload) {
        String key = String.valueOf(payload.getJobPostingId());
        DomainEventEnvelopeDTO<JobExtractionRequestedEventDTO> envelope =
                DomainEventEnvelopeDTO.of(jobExtractionRequestedTopic, MDC.get(CORRELATION_ID_MDC_KEY), payload);
        publishSync(jobExtractionRequestedTopic, key, envelope);
    }

    public void publishJobComparisonRequested(JobComparisonRequestedEventDTO payload) {
        String key = String.valueOf(payload.getComparisonId());
        DomainEventEnvelopeDTO<JobComparisonRequestedEventDTO> envelope =
                DomainEventEnvelopeDTO.of(jobComparisonRequestedTopic, MDC.get(CORRELATION_ID_MDC_KEY), payload);
        publishSync(jobComparisonRequestedTopic, key, envelope);
    }

    public void publishApplicationSelected(ApplicationSelectedEventDTO payload) {
        String key = String.valueOf(payload.getUserId());
        DomainEventEnvelopeDTO<ApplicationSelectedEventDTO> envelope =
                DomainEventEnvelopeDTO.of(applicationSelectedTopic, MDC.get(CORRELATION_ID_MDC_KEY), payload);
        publishAsync(applicationSelectedTopic, key, envelope);
    }

    public void publishApplicationSubmitted(ApplicationSubmittedEventDTO payload) {
        String key = String.valueOf(payload.getUserId());
        DomainEventEnvelopeDTO<ApplicationSubmittedEventDTO> envelope =
                DomainEventEnvelopeDTO.of(applicationSubmittedTopic, MDC.get(CORRELATION_ID_MDC_KEY), payload);
        publishAsync(applicationSubmittedTopic, key, envelope);
    }

    private <T> void publishSync(String topic, String key, DomainEventEnvelopeDTO<T> envelope) {
        try {
            SendResult<String, Object> result = kafkaTemplate
                    .send(topic, key, envelope)
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            log.info("Published Kafka event [eventType={}, eventId={}, key={}, topic={}, partition={}, offset={}]",
                    envelope.getEventType(),
                    envelope.getEventId(),
                    key,
                    result.getRecordMetadata().topic(),
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing Kafka event: " + envelope.getEventId(), ie);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to publish Kafka event: " + envelope.getEventId(), ex);
        }
    }

    private <T> void publishAsync(String topic, String key, DomainEventEnvelopeDTO<T> envelope) {
        kafkaTemplate.send(topic, key, envelope)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish Kafka event [eventType={}, eventId={}, key={}, topic={}]: {}",
                                envelope.getEventType(),
                                envelope.getEventId(),
                                key,
                                topic,
                                ex.getMessage(),
                                ex);
                    } else {
                        log.info("Published Kafka event [eventType={}, eventId={}, key={}, topic={}, partition={}, offset={}]",
                                envelope.getEventType(),
                                envelope.getEventId(),
                                key,
                                result.getRecordMetadata().topic(),
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}