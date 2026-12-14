package com.applyflow.profile_service.entities;

import com.applyflow.profile_service.enums.ProficiencyLevel;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
        name = "profile_skills",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_profile_skills_profile_skill_name",
                        columnNames = {"profile_id", "skill_name"}
                )
        },
        indexes = {
                @Index(name = "idx_profile_skills_profile_id", columnList = "profile_id"),
                @Index(name = "idx_profile_skills_skill_name", columnList = "skill_name")
        }
)
public class ProfileSkillEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "profile_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_profile_skills_profile")
    )
    private CandidateProfileEntity profile;

    @NotBlank
    @Size(max = 100)
    @Column(name = "skill_name", nullable = false, length = 100)
    private String skillName;

    @Enumerated(EnumType.STRING)
    @Column(name = "proficiency_level", length = 30)
    private ProficiencyLevel proficiencyLevel;

    @Column(name = "years_of_experience", nullable = false)
    private int yearsOfExperience = 0;
}