package com.applyflow.job_service.entities;

import com.applyflow.job_service.enums.SavedJobStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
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
        name = "saved_jobs",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_saved_jobs_user_job_posting",
                        columnNames = {"user_id", "job_posting_id"}
                )
        },
        indexes = {
                @Index(name = "idx_saved_jobs_user_id", columnList = "user_id"),
                @Index(name = "idx_saved_jobs_job_posting_id", columnList = "job_posting_id"),
                @Index(name = "idx_saved_jobs_user_status", columnList = "user_id, saved_job_status")
        }
)
public class SavedJobEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "job_posting_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_saved_jobs_job_posting")
    )
    private JobPostingEntity jobPosting;

    @Column(name = "capture_id")
    private Long captureId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "saved_job_status", nullable = false, length = 30)
    private SavedJobStatus savedJobStatus;

    @OneToOne(mappedBy = "savedJob", fetch = FetchType.LAZY)
    private JobApplicationEntity jobApplication;

    @Column(name = "saved_at", nullable = false, updatable = false)
    private LocalDateTime savedAt;

    @PrePersist
    protected void onCreate() {
        if (this.savedAt == null) {
            this.savedAt = LocalDateTime.now();
        }
    }

    public void setJobApplication(JobApplicationEntity jobApplication) {
        this.jobApplication = jobApplication;
        if (jobApplication != null && jobApplication.getSavedJob() != this) {
            jobApplication.setSavedJob(this);
        }
    }
}