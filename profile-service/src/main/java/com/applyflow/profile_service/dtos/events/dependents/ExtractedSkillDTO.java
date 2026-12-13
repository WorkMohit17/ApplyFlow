package com.applyflow.profile_service.dtos.events.dependents;

import com.applyflow.profile_service.enums.ProficiencyLevel;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExtractedSkillDTO {

    private String skillName;
    private String normalizedSkill;
    private String category;
    private ProficiencyLevel proficiency;
    private Integer yearsOfExperience;
    private Integer confidence;
}