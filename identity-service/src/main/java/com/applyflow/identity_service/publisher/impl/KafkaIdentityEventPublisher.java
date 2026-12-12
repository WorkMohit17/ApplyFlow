package com.applyflow.identity_service.publisher.impl;

import com.applyflow.identity_service.events.DomainEventEnvelopeDTO;
import com.applyflow.identity_service.events.UserDeletedEventDTO;
import com.applyflow.identity_service.events.UserRegisteredEventDTO;
import com.applyflow.identity_service.entities.UserEntity;
import com.applyflow.identity_service.publisher.IdentityEventPublisher;
import com.applyflow.identity_service.security.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaIdentityEventPublisher implements IdentityEventPublisher {

    public static final String EVENT_USER_REGISTERED = "identity.user.registered";
    public static final String EVENT_USER_DELETED = "identity.user.deleted";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.kafka.topics.user-registered}")
    private String userRegisteredTopic;

    @Value("${app.kafka.topics.user-deleted}")
    private String userDeletedTopic;

    @Override
    public void publishUserRegistered(UserEntity user) {
        String key = String.valueOf(user.getId());
        String correlationId = MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);

        UserRegisteredEventDTO payload = UserRegisteredEventDTO.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .status(user.getStatus().name())
                .registeredAt(DomainEventEnvelopeDTO.formatUtc(user.getEmailVerifiedAt()))
                .build();

        DomainEventEnvelopeDTO<UserRegisteredEventDTO> event =
                DomainEventEnvelopeDTO.of(EVENT_USER_REGISTERED, correlationId, payload);

        sendEvent(userRegisteredTopic, key, event);
    }

    @Override
    public void publishUserDeleted(Long userId, LocalDateTime deletedAt) {
        String key = String.valueOf(userId);
        String correlationId = MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);

        UserDeletedEventDTO payload = UserDeletedEventDTO.builder()
                .userId(userId)
                .deletedAt(DomainEventEnvelopeDTO.formatUtc(deletedAt))
                .build();

        DomainEventEnvelopeDTO<UserDeletedEventDTO> event =
                DomainEventEnvelopeDTO.of(EVENT_USER_DELETED, correlationId, payload);

        sendEvent(userDeletedTopic, key, event);
    }

    private void sendEvent(String topic, String key, DomainEventEnvelopeDTO<?> event) {
        kafkaTemplate.send(topic, key, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error(
                                "Failed to publish Kafka event type={} eventId={} userId={} topic={}: {}",
                                event.getEventType(), event.getEventId(), key, topic, ex.getMessage(), ex
                        );
                    } else {
                        log.info(
                                "Published Kafka event type={} eventId={} userId={} topic={} partition={} offset={}",
                                event.getEventType(),
                                event.getEventId(),
                                key,
                                topic,
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset()
                        );
                    }
                });
    }
}