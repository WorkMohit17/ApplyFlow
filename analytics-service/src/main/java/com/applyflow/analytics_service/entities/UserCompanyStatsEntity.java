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
        name = "user_company_stats",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_user_company_stats_user_company",
                        columnNames = {"user_id", "company_name"}
                )
        },
        indexes = {
                @Index(name = "idx_user_company_stats_user_id", columnList = "user_id"),
                @Index(name = "idx_user_company_stats_user_job_count", columnList = "user_id, job_count")
        }
)
public class UserCompanyStatsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_user_company_stats_user")
    )
    private UserAnalyticsSummaryEntity userSummary;

    @NotBlank
    @Size(max = 150)
    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(name = "job_count", nullable = false)
    private int jobCount = 0;

    @Column(name = "applied_count", nullable = false)
    private int appliedCount = 0;

    @NotNull
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }
}