package com.applyflow.job_service.entities;

import com.applyflow.job_service.enums.SkillImportance;
import com.applyflow.job_service.enums.SkillType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "job_posting_skills",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_job_posting_skills_posting_skill",
                        columnNames = {"job_posting_id", "skill_id"}
                )
        },
        indexes = {
                @Index(name = "idx_job_posting_skills_job_posting_id", columnList = "job_posting_id"),
                @Index(name = "idx_job_posting_skills_skill_id", columnList = "skill_id")
        }
)
public class JobPostingSkillEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "job_posting_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_job_posting_skills_job_posting")
    )
    private JobPostingEntity jobPosting;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "skill_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_job_posting_skills_skill")
    )
    private SkillEntity skill;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "skill_type", nullable = false, length = 30)
    private SkillType skillType;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "skill_importance", nullable = false, length = 30)
    private SkillImportance skillImportance;
}