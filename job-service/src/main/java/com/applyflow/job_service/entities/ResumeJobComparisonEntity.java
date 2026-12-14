package com.applyflow.job_service.entities;

import com.applyflow.job_service.enums.ComparisonStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "resume_job_comparisons",
        indexes = {
                @Index(name = "idx_resume_job_comparisons_user_id", columnList = "user_id"),
                @Index(name = "idx_resume_job_comparisons_job_posting_id", columnList = "job_posting_id"),
                @Index(name = "idx_resume_job_comparisons_resume_posting", columnList = "resume_id, job_posting_id"),
                @Index(name = "idx_resume_job_comparisons_status", columnList = "status")
        }
)
public class ResumeJobComparisonEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @NotNull
    @Column(name = "profile_id", nullable = false)
    private Long profileId;

    @NotNull
    @Column(name = "resume_id", nullable = false)
    private Long resumeId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "job_posting_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_resume_job_comparisons_job_posting")
    )
    private JobPostingEntity jobPosting;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ComparisonStatus status;

    @Column(name = "match_percentage", precision = 5, scale = 2)
    private BigDecimal matchPercentage;

    @Column(name = "match_skill_count")
    private Long matchSkillCount;

    @Column(name = "missing_skill_count")
    private Long missingSkillCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "comparison_report")
    private Map<String, Object> comparisonReport;

    @Size(max = 100)
    @Column(name = "quota_reservation_key", length = 100)
    private String quotaReservationKey;

    @Column(name = "attempt_count", nullable = false)
    private Long attemptCount = 0L;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}