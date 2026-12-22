package com.applyflow.billing_service.consumer;

import com.applyflow.billing_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.billing_service.dtos.events.envelopes.UserDeletedEnvelope;
import com.applyflow.billing_service.dtos.events.envelopes.UserRegisteredEnvelope;
import com.applyflow.billing_service.services.WalletService;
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
public class UserEventConsumer {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final WalletService walletService;

    @KafkaListener(
            topics = "${app.kafka.topics.user-registered}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "userRegisteredKafkaListenerContainerFactory"
    )
    public void onUserRegistered(
            @Payload(required = false) UserRegisteredEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            @Header(name = KafkaHeaders.RECEIVED_PARTITION, required = false) Integer partition,
            @Header(name = KafkaHeaders.OFFSET, required = false) Long offset,
            Acknowledgment acknowledgment
    ) {
        log.info("Received UserRegisteredEvent [topic={}, key={}, partition={}, offset={}, eventId={}, userId={}]",
                topic,
                key,
                partition,
                offset,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getUserId() : null);

        handleEnvelope(
                envelope,
                topic,
                acknowledgment,
                walletService::provisionWalletForRegisteredUser
        );
    }

    @KafkaListener(
            topics = "${app.kafka.topics.user-deleted}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "userDeletedKafkaListenerContainerFactory"
    )
    public void onUserDeleted(
            @Payload(required = false) UserDeletedEnvelope envelope,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
            @Header(name = KafkaHeaders.RECEIVED_PARTITION, required = false) Integer partition,
            @Header(name = KafkaHeaders.OFFSET, required = false) Long offset,
            Acknowledgment acknowledgment
    ) {
        log.info("Received UserDeletedEvent [topic={}, key={}, partition={}, offset={}, eventId={}, userId={}]",
                topic,
                key,
                partition,
                offset,
                envelope != null ? envelope.getEventId() : null,
                envelope != null && envelope.getData() != null ? envelope.getData().getUserId() : null);

        handleEnvelope(
                envelope,
                topic,
                acknowledgment,
                walletService::closeWalletForDeletedUser
        );
    }

    private <T, E extends DomainEventEnvelopeDTO<T>> void handleEnvelope(
            E envelope,
            String topic,
            Acknowledgment acknowledgment,
            BiConsumer<E, String> processor
    ) {
        if (envelope == null
                || envelope.getEventId() == null
                || envelope.getEventId().isBlank()
                || envelope.getData() == null) {
            throw new IllegalArgumentException(
                    "Received invalid or empty Kafka event envelope on topic: " + topic
            );
        }

        String correlationId = envelope.getCorrelationId();
        boolean mdcSet = false;
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CORRELATION_ID_MDC_KEY, correlationId.trim());
            mdcSet = true;
        }

        try {
            processor.accept(envelope, topic);
            acknowledgment.acknowledge();
            log.debug("Acknowledged Kafka event [topic={}, eventId={}]", topic, envelope.getEventId());
        } finally {
            if (mdcSet) {
                MDC.remove(CORRELATION_ID_MDC_KEY);
            }
        }
    }
}