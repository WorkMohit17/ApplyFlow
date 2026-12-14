package com.applyflow.profile_service.entities;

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
        name = "projects",
        indexes = {
                @Index(name = "idx_projects_profile_id", columnList = "profile_id")
        }
)
public class ProjectEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "profile_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_projects_profile")
    )
    private CandidateProfileEntity profile;

    @NotBlank
    @Size(max = 150)
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "project_tech_stack",
            joinColumns = @JoinColumn(
                    name = "project_id",
                    nullable = false,
                    foreignKey = @ForeignKey(name = "fk_project_tech_stack_project")
            )
    )
    @Column(name = "technology", nullable = false, length = 100)
    private List<String> techStack = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "project_extracted_bullets",
            joinColumns = @JoinColumn(
                    name = "project_id",
                    nullable = false,
                    foreignKey = @ForeignKey(name = "fk_project_extracted_bullets_project")
            )
    )
    @OrderColumn(name = "bullet_order")
    @Column(name = "bullet_text", nullable = false, columnDefinition = "TEXT")
    private List<String> extractedBullets = new ArrayList<>();

    @Size(max = 512)
    @Column(name = "project_url", length = 512)
    private String projectUrl;

    @Column(name = "start_date")
    private LocalDateTime startDate;

    @Column(name = "end_date")
    private LocalDateTime endDate;
}