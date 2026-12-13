package com.applyflow.profile_service.dtos.events.dependents;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExtractedProfileDTO {

    private String fullName;
    private String email;
    private String phoneNumber;
    private String location;
    private String headline;
    private String summary;
    private Integer totalExperienceMonths;
    private List<ExtractedSkillDTO> skills;
    private List<ExtractedExperienceEntryDTO> experienceEntries;
    private List<ExtractedEducationEntryDTO> educationEntries;
    private List<ExtractedProjectDTO> projects;
    private List<ExtractedCertificationDTO> certifications;
}