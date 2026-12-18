package com.applyflow.job_service.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "skills",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_skills_slug", columnNames = "slug")
        },
        indexes = {
                @Index(name = "idx_skills_name", columnList = "name")
        }
)
public class SkillEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 100)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @NotBlank
    @Size(max = 120)
    @Column(name = "slug", nullable = false, unique = true, length = 120)
    private String slug;

    @OneToMany(mappedBy = "skill", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<JobPostingSkillEntity> jobPostingSkills = new ArrayList<>();

    public void addJobPostingSkill(JobPostingSkillEntity jobPostingSkill) {
        jobPostingSkills.add(jobPostingSkill);
        jobPostingSkill.setSkill(this);
    }

    public void removeJobPostingSkill(JobPostingSkillEntity jobPostingSkill) {
        jobPostingSkills.remove(jobPostingSkill);
        jobPostingSkill.setSkill(null);
    }
}