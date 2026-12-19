package com.applyflow.analytics_service.dtos.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class DomainEventEnvelopeDTO<T> {

    public static final String SCHEMA_VERSION = "1.0";
    private static final DateTimeFormatter ISO_UTC_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private String eventId;
    private String eventType;
    private String timestamp;
    private String version;
    private String correlationId;
    private T data;

    public static <T> DomainEventEnvelopeDTO<T> of(String eventType, String correlationId, T data) {
        String resolvedCorrelationId = (correlationId == null || correlationId.isBlank())
                ? "req-" + UUID.randomUUID().toString().substring(0, 8)
                : correlationId;

        return DomainEventEnvelopeDTO.<T>builder()
                .eventId(UUID.randomUUID().toString())
                .eventType(eventType)
                .timestamp(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString())
                .version(SCHEMA_VERSION)
                .correlationId(resolvedCorrelationId)
                .data(data)
                .build();
    }

    public static String formatUtc(LocalDateTime dateTime) {
        LocalDateTime effective = (dateTime != null) ? dateTime : LocalDateTime.now();
        return effective
                .atZone(ZoneId.systemDefault())
                .withZoneSameInstant(ZoneOffset.UTC)
                .format(ISO_UTC_FORMATTER);
    }
}