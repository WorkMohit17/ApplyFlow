package com.applyflow.job_service.entities;

import com.applyflow.job_service.enums.ApplicationStatus;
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
        name = "job_applications",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_job_applications_saved_job_id", columnNames = "saved_job_id"),
                @UniqueConstraint(
                        name = "uk_job_applications_user_job_posting",
                        columnNames = {"user_id", "job_posting_id"}
                )
        },
        indexes = {
                @Index(name = "idx_job_applications_user_id", columnList = "user_id"),
                @Index(name = "idx_job_applications_job_posting_id", columnList = "job_posting_id"),
                @Index(name = "idx_job_applications_user_status", columnList = "user_id, status")
        }
)
public class JobApplicationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "saved_job_id",
            unique = true,
            foreignKey = @ForeignKey(name = "fk_job_applications_saved_job")
    )
    private SavedJobEntity savedJob;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "job_posting_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_job_applications_job_posting")
    )
    private JobPostingEntity jobPosting;

    @NotNull
    @Column(name = "profile_id", nullable = false)
    private Long profileId;

    @NotNull
    @Column(name = "resume_id", nullable = false)
    private Long resumeId;

    @Size(max = 255)
    @Column(name = "selected_resume_name", length = 255)
    private String selectedResumeName;

    @NotBlank
    @Size(max = 200)
    @Column(name = "job_title", nullable = false, length = 200)
    private String jobTitle;

    @Size(max = 1000)
    @Column(name = "job_url", length = 1000)
    private String jobUrl;

    @Size(max = 150)
    @Column(name = "company_name", length = 150)
    private String companyName;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30, columnDefinition = "VARCHAR(30)")
    private ApplicationStatus status;

    @Column(name = "applied_at", nullable = false, updatable = false)
    private LocalDateTime appliedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.appliedAt == null) {
            this.appliedAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}