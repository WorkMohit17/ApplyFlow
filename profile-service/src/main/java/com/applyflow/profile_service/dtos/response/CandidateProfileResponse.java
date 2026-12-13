package com.applyflow.profile_service.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CandidateProfileResponse {

    private Long id;
    private Long userId;
    private Long resumeId;
    private Boolean isActive;
    private String fullName;
    private String email;
    private String phoneNumber;
    private String location;
    private String headline;
    private String summary;
    private int totalExperienceMonths;
    private int completenessScore;
    private List<ProfileSkillResponse> skills;
    private List<ExperienceEntryResponse> experiences;
    private List<EducationEntryResponse> educations;
    private List<ProjectResponse> projects;
    private List<CertificationResponse> certifications;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}