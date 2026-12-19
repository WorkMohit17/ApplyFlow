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
        name = "user_missing_skill_stats",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_user_missing_skill_user_normalized",
                        columnNames = {"user_id", "normalized_skill"}
                )
        },
        indexes = {
                @Index(name = "idx_user_missing_skill_user_id", columnList = "user_id"),
                @Index(name = "idx_user_missing_skill_user_missing_count", columnList = "user_id, missing_count"),
                @Index(name = "idx_user_missing_skill_user_category", columnList = "user_id, category")
        }
)
public class UserMissingSkillStatsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_user_missing_skill_stats_user")
    )
    private UserAnalyticsSummaryEntity userSummary;

    @NotBlank
    @Size(max = 120)
    @Column(name = "normalized_skill", nullable = false, length = 120)
    private String normalizedSkill;

    @NotBlank
    @Size(max = 100)
    @Column(name = "skill_name", nullable = false, length = 100)
    private String skillName;

    @Size(max = 100)
    @Column(name = "category", length = 100)
    private String category;

    @Column(name = "missing_count", nullable = false)
    private int missingCount = 0;

    @Column(name = "high_importance_count", nullable = false)
    private int highImportanceCount = 0;

    @NotNull
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }
}