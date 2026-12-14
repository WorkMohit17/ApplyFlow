package com.applyflow.job_service.entities;

import com.applyflow.job_service.enums.ExtractionStatus;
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
        name = "job_captures",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_job_captures_idempotency_key", columnNames = "idempotency_key")
        },
        indexes = {
                @Index(name = "idx_job_captures_user_id", columnList = "user_id"),
                @Index(name = "idx_job_captures_job_posting_id", columnList = "job_posting_id"),
                @Index(name = "idx_job_captures_raw_text_hash", columnList = "raw_text_hash"),
                @Index(name = "idx_job_captures_capture_status", columnList = "capture_status")
        }
)
public class JobCaptureEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "job_posting_id",
            foreignKey = @ForeignKey(name = "fk_job_captures_job_posting")
    )
    private JobPostingEntity jobPosting;

    @NotBlank
    @Size(max = 1000)
    @Column(name = "page_url", nullable = false, length = 1000)
    private String pageUrl;

    @Size(max = 255)
    @Column(name = "page_title", length = 255)
    private String pageTitle;

    @Column(name = "raw_text", columnDefinition = "TEXT")
    private String rawText;

    @Size(max = 64)
    @Column(name = "raw_text_hash", length = 64)
    private String rawTextHash;

    @NotBlank
    @Size(max = 100)
    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false, length = 100)
    private String idempotencyKey;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "capture_status", nullable = false, length = 30)
    private ExtractionStatus captureStatus;

    @Column(name = "captured_at", nullable = false, updatable = false)
    private LocalDateTime capturedAt;

    @PrePersist
    protected void onCreate() {
        if (this.capturedAt == null) {
            this.capturedAt = LocalDateTime.now();
        }
    }
}