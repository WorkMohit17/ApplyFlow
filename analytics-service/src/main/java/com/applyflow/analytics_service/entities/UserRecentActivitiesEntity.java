package com.applyflow.analytics_service.entities;

import com.applyflow.analytics_service.enums.ActivityReferenceType;
import com.applyflow.analytics_service.enums.ActivityType;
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
        name = "user_recent_activities",
        indexes = {
                @Index(name = "idx_user_recent_activities_user_occurred_at", columnList = "user_id, occurred_at"),
                @Index(name = "idx_user_recent_activities_user_type", columnList = "user_id, activity_type"),
                @Index(name = "idx_user_recent_activities_reference", columnList = "reference_type, reference_id")
        }
)
public class UserRecentActivitiesEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_user_recent_activities_user")
    )
    private UserAnalyticsSummaryEntity userSummary;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 50)
    private ActivityType activityType;

    @NotBlank
    @Size(max = 200)
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Size(max = 150)
    @Column(name = "company_name", length = 150)
    private String companyName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type", length = 50)
    private ActivityReferenceType referenceType;

    @Column(name = "reference_id")
    private Long referenceId;

    @NotNull
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    @PrePersist
    protected void onCreate() {
        if (this.occurredAt == null) {
            this.occurredAt = LocalDateTime.now();
        }
    }
}