package com.applyflow.profile_service.mappers;

import com.applyflow.profile_service.dtos.events.dependents.*;
import com.applyflow.profile_service.dtos.request.*;
import com.applyflow.profile_service.dtos.response.*;
import com.applyflow.profile_service.entities.*;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ProfileMapper {

    // =========================================================================
    // Entity -> Response DTO
    // =========================================================================

    public CandidateProfileResponse toResponse(CandidateProfileEntity entity) {
        if (entity == null) {
            return null;
        }

        return CandidateProfileResponse.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .resumeId(entity.getResume() != null ? entity.getResume().getId() : null)
                .isActive(entity.getIsActive())
                .fullName(entity.getFullName())
                .email(entity.getEmail())
                .phoneNumber(entity.getPhoneNumber())
                .location(entity.getLocation())
                .headline(entity.getHeadline())
                .summary(entity.getSummary())
                .totalExperienceMonths(entity.getTotalExperienceMonths())
                .completenessScore(entity.getCompletenessScore())
                .skills(mapList(entity.getSkills(), this::toSkillResponse))
                .experiences(mapList(entity.getExperiences(), this::toExperienceResponse))
                .educations(mapList(entity.getEducations(), this::toEducationResponse))
                .projects(mapList(entity.getProjects(), this::toProjectResponse))
                .certifications(mapList(entity.getCertifications(), this::toCertificationResponse))
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public ProfileSkillResponse toSkillResponse(ProfileSkillEntity entity) {
        if (entity == null) {
            return null;
        }
        return ProfileSkillResponse.builder()
                .id(entity.getId())
                .skillName(entity.getSkillName())
                .proficiencyLevel(entity.getProficiencyLevel())
                .yearsOfExperience(entity.getYearsOfExperience())
                .build();
    }

    public ExperienceEntryResponse toExperienceResponse(ExperienceEntryEntity entity) {
        if (entity == null) {
            return null;
        }
        return ExperienceEntryResponse.builder()
                .id(entity.getId())
                .companyName(entity.getCompanyName())
                .jobTitle(entity.getJobTitle())
                .employmentType(entity.getEmploymentType())
                .location(entity.getLocation())
                .startDate(entity.getStartDate())
                .endDate(entity.getEndDate())
                .isCurrent(entity.getIsCurrent())
                .description(entity.getDescription())
                .extractedSkills(entity.getExtractedSkills() != null ? new ArrayList<>(entity.getExtractedSkills()) : List.of())
                .build();
    }

    public EducationEntryResponse toEducationResponse(EducationEntryEntity entity) {
        if (entity == null) {
            return null;
        }
        return EducationEntryResponse.builder()
                .id(entity.getId())
                .degree(entity.getDegree())
                .field(entity.getField())
                .institution(entity.getInstitution())
                .cgpa(entity.getCgpa())
                .percentage(entity.getPercentage())
                .scale(entity.getScale())
                .startYear(entity.getStartYear())
                .endYear(entity.getEndYear())
                .build();
    }

    public ProjectResponse toProjectResponse(ProjectEntity entity) {
        if (entity == null) {
            return null;
        }
        return ProjectResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .description(entity.getDescription())
                .techStack(entity.getTechStack() != null ? new ArrayList<>(entity.getTechStack()) : List.of())
                .extractedBullets(entity.getExtractedBullets() != null ? new ArrayList<>(entity.getExtractedBullets()) : List.of())
                .projectUrl(entity.getProjectUrl())
                .startDate(entity.getStartDate())
                .endDate(entity.getEndDate())
                .build();
    }

    public CertificationResponse toCertificationResponse(CertificationEntity entity) {
        if (entity == null) {
            return null;
        }
        return CertificationResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .issuer(entity.getIssuer())
                .credentialUrl(entity.getCredentialUrl())
                .issueDate(entity.getIssueDate())
                .expiryDate(entity.getExpiryDate())
                .build();
    }

    // =========================================================================
    // Request DTO -> Entity (ID-aware reconciliation for orphanRemoval = true)
    // =========================================================================

    public void updateEntityFromRequest(ProfileUpdateRequest request, CandidateProfileEntity entity) {
        if (request == null || entity == null) {
            return;
        }

        if (request.getIsActive() != null) {
            entity.setIsActive(request.getIsActive());
        }
        if (request.getFullName() != null) {
            entity.setFullName(request.getFullName());
        }
        if (request.getEmail() != null) {
            entity.setEmail(request.getEmail());
        }
        if (request.getPhoneNumber() != null) {
            entity.setPhoneNumber(request.getPhoneNumber());
        }
        if (request.getLocation() != null) {
            entity.setLocation(request.getLocation());
        }
        if (request.getHeadline() != null) {
            entity.setHeadline(request.getHeadline());
        }
        if (request.getSummary() != null) {
            entity.setSummary(request.getSummary());
        }
        if (request.getTotalExperienceMonths() != null) {
            entity.setTotalExperienceMonths(request.getTotalExperienceMonths());
        }

        if (request.getSkills() != null) {
            reconcileSkills(request.getSkills(), entity);
        }
        if (request.getExperiences() != null) {
            reconcileExperiences(request.getExperiences(), entity);
        }
        if (request.getEducations() != null) {
            reconcileEducations(request.getEducations(), entity);
        }
        if (request.getProjects() != null) {
            reconcileProjects(request.getProjects(), entity);
        }
        if (request.getCertifications() != null) {
            reconcileCertifications(request.getCertifications(), entity);
        }

        entity.setCompletenessScore(calculateCompletenessScore(entity));
    }

    private void reconcileSkills(List<ProfileSkillRequest> requests, CandidateProfileEntity profile) {
        Map<Long, ProfileSkillEntity> existingById = profile.getSkills().stream()
                .filter(s -> s.getId() != null)
                .collect(Collectors.toMap(ProfileSkillEntity::getId, Function.identity()));

        Set<Long> retainedIds = new HashSet<>();
        List<ProfileSkillEntity> additions = new ArrayList<>();

        for (ProfileSkillRequest req : requests) {
            ProfileSkillEntity target = (req.getId() != null) ? existingById.get(req.getId()) : null;
            if (target != null) {
                retainedIds.add(target.getId());
                applySkillRequest(req, target);
            } else {
                ProfileSkillEntity created = new ProfileSkillEntity();
                applySkillRequest(req, created);
                additions.add(created);
            }
        }

        profile.getSkills().removeIf(existing -> existing.getId() == null || !retainedIds.contains(existing.getId()));
        additions.forEach(profile::addSkill);
    }

    private void applySkillRequest(ProfileSkillRequest req, ProfileSkillEntity target) {
        target.setSkillName(req.getSkillName().trim());
        target.setProficiencyLevel(req.getProficiencyLevel());
        target.setYearsOfExperience(req.getYearsOfExperience() != null ? req.getYearsOfExperience() : 0);
    }

    private void reconcileExperiences(List<ExperienceEntryRequest> requests, CandidateProfileEntity profile) {
        Map<Long, ExperienceEntryEntity> existingById = profile.getExperiences().stream()
                .filter(e -> e.getId() != null)
                .collect(Collectors.toMap(ExperienceEntryEntity::getId, Function.identity()));

        Set<Long> retainedIds = new HashSet<>();
        List<ExperienceEntryEntity> additions = new ArrayList<>();

        for (ExperienceEntryRequest req : requests) {
            ExperienceEntryEntity target = (req.getId() != null) ? existingById.get(req.getId()) : null;
            if (target != null) {
                retainedIds.add(target.getId());
                applyExperienceRequest(req, target);
            } else {
                ExperienceEntryEntity created = new ExperienceEntryEntity();
                applyExperienceRequest(req, created);
                additions.add(created);
            }
        }

        profile.getExperiences().removeIf(existing -> existing.getId() == null || !retainedIds.contains(existing.getId()));
        additions.forEach(profile::addExperience);
    }

    private void applyExperienceRequest(ExperienceEntryRequest req, ExperienceEntryEntity target) {
        target.setCompanyName(req.getCompanyName());
        target.setJobTitle(req.getJobTitle());
        target.setEmploymentType(req.getEmploymentType());
        target.setLocation(req.getLocation());
        target.setStartDate(req.getStartDate());
        target.setEndDate(req.getEndDate());
        target.setIsCurrent(Boolean.TRUE.equals(req.getIsCurrent()));
        target.setDescription(req.getDescription());
        target.setExtractedSkills(req.getExtractedSkills() != null ? new ArrayList<>(req.getExtractedSkills()) : new ArrayList<>());
    }

    private void reconcileEducations(List<EducationEntryRequest> requests, CandidateProfileEntity profile) {
        Map<Long, EducationEntryEntity> existingById = profile.getEducations().stream()
                .filter(e -> e.getId() != null)
                .collect(Collectors.toMap(EducationEntryEntity::getId, Function.identity()));

        Set<Long> retainedIds = new HashSet<>();
        List<EducationEntryEntity> additions = new ArrayList<>();

        for (EducationEntryRequest req : requests) {
            EducationEntryEntity target = (req.getId() != null) ? existingById.get(req.getId()) : null;
            if (target != null) {
                retainedIds.add(target.getId());
                applyEducationRequest(req, target);
            } else {
                EducationEntryEntity created = new EducationEntryEntity();
                applyEducationRequest(req, created);
                additions.add(created);
            }
        }

        profile.getEducations().removeIf(existing -> existing.getId() == null || !retainedIds.contains(existing.getId()));
        additions.forEach(profile::addEducation);
    }

    private void applyEducationRequest(EducationEntryRequest req, EducationEntryEntity target) {
        target.setDegree(req.getDegree());
        target.setField(req.getField());
        target.setInstitution(req.getInstitution());
        target.setCgpa(req.getCgpa());
        target.setPercentage(req.getPercentage());
        target.setScale(req.getScale());
        target.setStartYear(req.getStartYear());
        target.setEndYear(req.getEndYear());
    }

    private void reconcileProjects(List<ProjectRequest> requests, CandidateProfileEntity profile) {
        Map<Long, ProjectEntity> existingById = profile.getProjects().stream()
                .filter(p -> p.getId() != null)
                .collect(Collectors.toMap(ProjectEntity::getId, Function.identity()));

        Set<Long> retainedIds = new HashSet<>();
        List<ProjectEntity> additions = new ArrayList<>();

        for (ProjectRequest req : requests) {
            ProjectEntity target = (req.getId() != null) ? existingById.get(req.getId()) : null;
            if (target != null) {
                retainedIds.add(target.getId());
                applyProjectRequest(req, target);
            } else {
                ProjectEntity created = new ProjectEntity();
                applyProjectRequest(req, created);
                additions.add(created);
            }
        }

        profile.getProjects().removeIf(existing -> existing.getId() == null || !retainedIds.contains(existing.getId()));
        additions.forEach(profile::addProject);
    }

    private void applyProjectRequest(ProjectRequest req, ProjectEntity target) {
        target.setName(req.getName());
        target.setDescription(req.getDescription());
        target.setTechStack(req.getTechStack() != null ? new ArrayList<>(req.getTechStack()) : new ArrayList<>());
        target.setExtractedBullets(req.getExtractedBullets() != null ? new ArrayList<>(req.getExtractedBullets()) : new ArrayList<>());
        target.setProjectUrl(req.getProjectUrl());
        target.setStartDate(req.getStartDate());
        target.setEndDate(req.getEndDate());
    }

    private void reconcileCertifications(List<CertificationRequest> requests, CandidateProfileEntity profile) {
        Map<Long, CertificationEntity> existingById = profile.getCertifications().stream()
                .filter(c -> c.getId() != null)
                .collect(Collectors.toMap(CertificationEntity::getId, Function.identity()));

        Set<Long> retainedIds = new HashSet<>();
        List<CertificationEntity> additions = new ArrayList<>();

        for (CertificationRequest req : requests) {
            CertificationEntity target = (req.getId() != null) ? existingById.get(req.getId()) : null;
            if (target != null) {
                retainedIds.add(target.getId());
                applyCertificationRequest(req, target);
            } else {
                CertificationEntity created = new CertificationEntity();
                applyCertificationRequest(req, created);
                additions.add(created);
            }
        }

        profile.getCertifications().removeIf(existing -> existing.getId() == null || !retainedIds.contains(existing.getId()));
        additions.forEach(profile::addCertification);
    }

    private void applyCertificationRequest(CertificationRequest req, CertificationEntity target) {
        target.setName(req.getName());
        target.setIssuer(req.getIssuer());
        target.setCredentialUrl(req.getCredentialUrl());
        target.setIssueDate(req.getIssueDate());
        target.setExpiryDate(req.getExpiryDate());
    }

    // =========================================================================
    // Kafka AI ExtractedProfileDTO -> Entity
    // =========================================================================

    public void populateFromExtractedProfile(ExtractedProfileDTO extracted, CandidateProfileEntity entity) {
        if (extracted == null || entity == null) {
            return;
        }

        entity.setFullName(extracted.getFullName());
        entity.setEmail(extracted.getEmail());
        entity.setPhoneNumber(extracted.getPhoneNumber());
        entity.setLocation(extracted.getLocation());
        entity.setHeadline(extracted.getHeadline());
        entity.setSummary(extracted.getSummary());
        entity.setTotalExperienceMonths(
                extracted.getTotalExperienceMonths() != null ? Math.max(0, extracted.getTotalExperienceMonths()) : 0
        );

        entity.getSkills().clear();
        if (extracted.getSkills() != null) {
            Set<String> seenSkills = new HashSet<>();
            for (ExtractedSkillDTO dto : extracted.getSkills()) {
                if (dto.getSkillName() == null || dto.getSkillName().isBlank()) {
                    continue;
                }
                String trimmedName = dto.getSkillName().trim();
                if (!seenSkills.add(trimmedName.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                ProfileSkillEntity skill = new ProfileSkillEntity();
                skill.setSkillName(trimmedName);
                skill.setProficiencyLevel(dto.getProficiency());
                skill.setYearsOfExperience(dto.getYearsOfExperience() != null ? Math.max(0, dto.getYearsOfExperience()) : 0);
                entity.addSkill(skill);
            }
        }

        entity.getExperiences().clear();
        if (extracted.getExperienceEntries() != null) {
            for (ExtractedExperienceEntryDTO dto : extracted.getExperienceEntries()) {
                ExperienceEntryEntity exp = new ExperienceEntryEntity();
                exp.setCompanyName(dto.getCompanyName());
                exp.setJobTitle(dto.getJobTitle());
                exp.setEmploymentType(dto.getEmploymentType());
                exp.setLocation(dto.getLocation());
                exp.setStartDate(toStartOfDay(dto.getStartDate()));
                exp.setEndDate(toStartOfDay(dto.getEndDate()));
                exp.setIsCurrent(Boolean.TRUE.equals(dto.getIsCurrent()));
                exp.setDescription(mergeDescriptionAndBullets(dto.getDescription(), dto.getExtractedBullets()));
                exp.setExtractedSkills(new ArrayList<>());
                entity.addExperience(exp);
            }
        }

        entity.getEducations().clear();
        if (extracted.getEducationEntries() != null) {
            for (ExtractedEducationEntryDTO dto : extracted.getEducationEntries()) {
                EducationEntryEntity edu = new EducationEntryEntity();
                edu.setDegree(dto.getDegree());
                edu.setField(dto.getField());
                edu.setInstitution(dto.getInstitution());
                edu.setCgpa(dto.getCgpa());
                edu.setPercentage(dto.getPercentage());
                edu.setScale(dto.getScale());
                edu.setStartYear(yearToStartOfYear(dto.getStartYear()));
                edu.setEndYear(yearToStartOfYear(dto.getEndYear()));
                entity.addEducation(edu);
            }
        }

        entity.getProjects().clear();
        if (extracted.getProjects() != null) {
            for (ExtractedProjectDTO dto : extracted.getProjects()) {
                ProjectEntity project = new ProjectEntity();
                project.setName(dto.getName());
                project.setDescription(dto.getDescription());
                project.setTechStack(dto.getTechStack() != null ? new ArrayList<>(dto.getTechStack()) : new ArrayList<>());
                project.setExtractedBullets(dto.getExtractedBullets() != null ? new ArrayList<>(dto.getExtractedBullets()) : new ArrayList<>());
                project.setProjectUrl(dto.getProjectUrl());
                project.setStartDate(toStartOfDay(dto.getStartDate()));
                project.setEndDate(toStartOfDay(dto.getEndDate()));
                entity.addProject(project);
            }
        }

        entity.getCertifications().clear();
        if (extracted.getCertifications() != null) {
            for (ExtractedCertificationDTO dto : extracted.getCertifications()) {
                CertificationEntity cert = new CertificationEntity();
                cert.setName(dto.getName());
                cert.setIssuer(dto.getIssuer());
                cert.setCredentialUrl(dto.getCredentialUrl());
                cert.setIssueDate(toStartOfDay(dto.getIssueDate()));
                cert.setExpiryDate(toStartOfDay(dto.getExpiryDate()));
                entity.addCertification(cert);
            }
        }

        entity.setCompletenessScore(calculateCompletenessScore(entity));
    }

    public int calculateCompletenessScore(CandidateProfileEntity entity) {
        int score = 0;
        if (hasText(entity.getFullName())) score += 10;
        if (hasText(entity.getEmail())) score += 10;
        if (hasText(entity.getPhoneNumber())) score += 5;
        if (hasText(entity.getLocation())) score += 5;
        if (hasText(entity.getHeadline())) score += 10;
        if (hasText(entity.getSummary())) score += 10;
        if (entity.getSkills() != null && !entity.getSkills().isEmpty()) score += 15;
        if (entity.getExperiences() != null && !entity.getExperiences().isEmpty()) score += 15;
        if (entity.getEducations() != null && !entity.getEducations().isEmpty()) score += 10;
        if (entity.getProjects() != null && !entity.getProjects().isEmpty()) score += 5;
        if (entity.getCertifications() != null && !entity.getCertifications().isEmpty()) score += 5;
        return Math.min(100, score);
    }

    private LocalDateTime toStartOfDay(LocalDate date) {
        return date != null ? date.atStartOfDay() : null;
    }

    private LocalDateTime yearToStartOfYear(Integer year) {
        return year != null ? LocalDateTime.of(year, 1, 1, 0, 0) : null;
    }

    private String mergeDescriptionAndBullets(String description, List<String> bullets) {
        boolean hasDesc = hasText(description);
        boolean hasBullets = bullets != null && !bullets.isEmpty();

        if (!hasDesc && !hasBullets) {
            return null;
        }
        if (!hasBullets) {
            return description.trim();
        }
        String joinedBullets = bullets.stream()
                .filter(this::hasText)
                .map(b -> "• " + b.trim())
                .collect(Collectors.joining("\n"));

        if (!hasDesc) {
            return joinedBullets;
        }
        return description.trim() + "\n" + joinedBullets;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private <S, T> List<T> mapList(List<S> source, Function<S, T> mapper) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        return source.stream().map(mapper).toList();
    }
}