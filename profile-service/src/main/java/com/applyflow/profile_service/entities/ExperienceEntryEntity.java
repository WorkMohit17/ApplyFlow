package com.applyflow.profile_service.entities;

import com.applyflow.profile_service.enums.EmploymentType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "experience_entries",
        indexes = {
                @Index(name = "idx_experience_entries_profile_id", columnList = "profile_id")
        }
)
public class ExperienceEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "profile_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_experience_entries_profile")
    )
    private CandidateProfileEntity profile;

    @NotBlank
    @Size(max = 150)
    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @NotBlank
    @Size(max = 150)
    @Column(name = "job_title", nullable = false, length = 150)
    private String jobTitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", length = 30)
    private EmploymentType employmentType;

    @Size(max = 150)
    @Column(name = "location", length = 150)
    private String location;

    @Column(name = "start_date")
    private LocalDateTime startDate;

    @Column(name = "end_date")
    private LocalDateTime endDate;

    @NotNull
    @Column(name = "is_current", nullable = false)
    private Boolean isCurrent = false;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "experience_extracted_skills",
            joinColumns = @JoinColumn(
                    name = "experience_entry_id",
                    nullable = false,
                    foreignKey = @ForeignKey(name = "fk_experience_extracted_skills_entry")
            )
    )
    @Column(name = "skill_name", nullable = false, length = 100)
    private List<String> extractedSkills = new ArrayList<>();
}