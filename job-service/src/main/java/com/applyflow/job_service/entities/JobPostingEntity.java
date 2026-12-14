package com.applyflow.job_service.entities;

import com.applyflow.job_service.enums.EmploymentType;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.WorkMode;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "job_posting",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_job_posting_url_hash", columnNames = "url_hash")
        },
        indexes = {
                @Index(name = "idx_job_posting_company_id", columnList = "company_id"),
                @Index(name = "idx_job_posting_content_hash", columnList = "content_hash"),
                @Index(name = "idx_job_posting_extraction_status", columnList = "extraction_status"),
                @Index(name = "idx_job_posting_source_domain", columnList = "source_domain")
        }
)
public class JobPostingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "company_id",
            foreignKey = @ForeignKey(name = "fk_job_posting_company")
    )
    private CompanyEntity company;

    @NotBlank
    @Size(max = 1000)
    @Column(name = "canonical_url", nullable = false, length = 1000)
    private String canonicalUrl;

    @NotBlank
    @Size(max = 64)
    @Column(name = "url_hash", nullable = false, unique = true, length = 64)
    private String urlHash;

    @Size(max = 64)
    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @NotBlank
    @Size(max = 200)
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Size(max = 150)
    @Column(name = "location", length = 150)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", length = 30)
    private WorkMode workMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", length = 30)
    private EmploymentType employmentType;

    @Column(name = "experience_min")
    private Integer experienceMin;

    @Column(name = "experience_max")
    private Integer experienceMax;

    @Column(name = "salary_min", precision = 15, scale = 2)
    private BigDecimal salaryMin;

    @Column(name = "salary_max", precision = 15, scale = 2)
    private BigDecimal salaryMax;

    @Size(max = 10)
    @Column(name = "salary_currency", length = 10)
    private String salaryCurrency;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extracted_json")
    private Map<String, Object> extractedJson;

    @Size(max = 100)
    @Column(name = "quota_reservation_key", length = 100)
    private String quotaReservationKey;

    @Column(name = "extraction_attempt_count", nullable = false)
    private int extractionAttemptCount = 0;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_status", nullable = false, length = 30)
    private ExtractionStatus extractionStatus;

    @Column(name = "extraction_error_message", columnDefinition = "TEXT")
    private String extractionErrorMessage;

    @Size(max = 255)
    @Column(name = "source_domain", length = 255)
    private String sourceDomain;

    @Column(name = "posted_at")
    private LocalDateTime postedAt;

    @OneToMany(mappedBy = "jobPosting", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<JobPostingSkillEntity> jobPostingSkills = new ArrayList<>();

    @OneToMany(mappedBy = "jobPosting", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<JobCaptureEntity> jobCaptures = new ArrayList<>();

    @OneToMany(mappedBy = "jobPosting", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SavedJobEntity> savedJobs = new ArrayList<>();

    @OneToMany(mappedBy = "jobPosting", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ResumeJobComparisonEntity> resumeComparisons = new ArrayList<>();

    @OneToMany(mappedBy = "jobPosting", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<JobApplicationEntity> jobApplications = new ArrayList<>();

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

    public void addJobPostingSkill(JobPostingSkillEntity jobPostingSkill) {
        jobPostingSkills.add(jobPostingSkill);
        jobPostingSkill.setJobPosting(this);
    }

    public void removeJobPostingSkill(JobPostingSkillEntity jobPostingSkill) {
        jobPostingSkills.remove(jobPostingSkill);
        jobPostingSkill.setJobPosting(null);
    }

    public void addJobCapture(JobCaptureEntity jobCapture) {
        jobCaptures.add(jobCapture);
        jobCapture.setJobPosting(this);
    }

    public void removeJobCapture(JobCaptureEntity jobCapture) {
        jobCaptures.remove(jobCapture);
        jobCapture.setJobPosting(null);
    }

    public void addSavedJob(SavedJobEntity savedJob) {
        savedJobs.add(savedJob);
        savedJob.setJobPosting(this);
    }

    public void removeSavedJob(SavedJobEntity savedJob) {
        savedJobs.remove(savedJob);
        savedJob.setJobPosting(null);
    }

    public void addResumeComparison(ResumeJobComparisonEntity comparison) {
        resumeComparisons.add(comparison);
        comparison.setJobPosting(this);
    }

    public void removeResumeComparison(ResumeJobComparisonEntity comparison) {
        resumeComparisons.remove(comparison);
        comparison.setJobPosting(null);
    }

    public void addJobApplication(JobApplicationEntity application) {
        jobApplications.add(application);
        application.setJobPosting(this);
    }

    public void removeJobApplication(JobApplicationEntity application) {
        jobApplications.remove(application);
        application.setJobPosting(null);
    }
}