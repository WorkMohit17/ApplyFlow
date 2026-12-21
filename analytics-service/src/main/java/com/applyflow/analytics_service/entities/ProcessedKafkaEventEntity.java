package com.applyflow.analytics_service.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "processed_kafka_events",
        indexes = {
                @Index(name = "idx_processed_kafka_events_topic", columnList = "topic"),
                @Index(name = "idx_processed_kafka_events_processed_at", columnList = "processed_at")
        }
)
public class ProcessedKafkaEventEntity {

    @Id
    @NotBlank
    @Size(max = 64)
    @Column(name = "event_id", nullable = false, updatable = false, length = 64)
    private String eventId;

    @NotBlank
    @Size(max = 150)
    @Column(name = "topic", nullable = false, updatable = false, length = 150)
    private String topic;

    @NotNull
    @Column(name = "processed_at", nullable = false, updatable = false)
    private LocalDateTime processedAt;

    @PrePersist
    protected void onCreate() {
        if (this.processedAt == null) {
            this.processedAt = LocalDateTime.now();
        }
    }
}