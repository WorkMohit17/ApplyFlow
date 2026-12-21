package com.applyflow.analytics_service.entities;

import com.applyflow.analytics_service.enums.EmploymentType;
import com.applyflow.analytics_service.enums.WorkMode;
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
        name = "analytics_job_metadata",
        indexes = {
                @Index(name = "idx_analytics_job_metadata_company_name", columnList = "company_name"),
                @Index(name = "idx_analytics_job_metadata_location", columnList = "location"),
                @Index(name = "idx_analytics_job_metadata_work_mode", columnList = "work_mode")
        }
)
public class AnalyticsJobMetadataEntity {

    @Id
    @NotNull
    @Column(name = "job_posting_id", nullable = false, updatable = false)
    private Long jobPostingId;

    @NotBlank
    @Size(max = 200)
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Size(max = 150)
    @Column(name = "company_name", length = 150)
    private String companyName;

    @Size(max = 150)
    @Column(name = "location", length = 150)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", length = 30)
    private WorkMode workMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", length = 30)
    private EmploymentType employmentType;

    @NotNull
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }
}