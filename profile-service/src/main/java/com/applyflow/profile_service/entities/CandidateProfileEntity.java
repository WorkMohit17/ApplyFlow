package com.applyflow.profile_service.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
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
        name = "candidate_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_candidate_profiles_resume_id", columnNames = "resume_id")
        },
        indexes = {
                @Index(name = "idx_candidate_profiles_user_id", columnList = "user_id"),
                @Index(name = "idx_candidate_profiles_user_active", columnList = "user_id, is_active")
        }
)
public class CandidateProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "resume_id",
            nullable = false,
            unique = true,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_candidate_profiles_resume")
    )
    private ResumeEntity resume;

    @NotNull
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = false;

    @Size(max = 100)
    @Column(name = "full_name", length = 100)
    private String fullName;

    @Email
    @Size(max = 255)
    @Column(name = "email", length = 255)
    private String email;

    @Size(max = 30)
    @Column(name = "phone_number", length = 30)
    private String phoneNumber;

    @Size(max = 150)
    @Column(name = "location", length = 150)
    private String location;

    @Size(max = 255)
    @Column(name = "headline", length = 255)
    private String headline;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "total_experience_months", nullable = false)
    private int totalExperienceMonths = 0;

    @Column(name = "completeness_score", nullable = false)
    private int completenessScore = 0;

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProfileSkillEntity> skills = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ExperienceEntryEntity> experiences = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<EducationEntryEntity> educations = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectEntity> projects = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CertificationEntity> certifications = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void addSkill(ProfileSkillEntity skill) {
        skills.add(skill);
        skill.setProfile(this);
    }

    public void removeSkill(ProfileSkillEntity skill) {
        skills.remove(skill);
        skill.setProfile(null);
    }

    public void addExperience(ExperienceEntryEntity experience) {
        experiences.add(experience);
        experience.setProfile(this);
    }

    public void removeExperience(ExperienceEntryEntity experience) {
        experiences.remove(experience);
        experience.setProfile(null);
    }

    public void addEducation(EducationEntryEntity education) {
        educations.add(education);
        education.setProfile(this);
    }

    public void removeEducation(EducationEntryEntity education) {
        educations.remove(education);
        education.setProfile(null);
    }

    public void addProject(ProjectEntity project) {
        projects.add(project);
        project.setProfile(this);
    }

    public void removeProject(ProjectEntity project) {
        projects.remove(project);
        project.setProfile(null);
    }

    public void addCertification(CertificationEntity certification) {
        certifications.add(certification);
        certification.setProfile(this);
    }

    public void removeCertification(CertificationEntity certification) {
        certifications.remove(certification);
        certification.setProfile(null);
    }
}