package com.applyflow.analytics_service.dtos.events.dependents;

import com.applyflow.analytics_service.enums.ComparisonSkillImportance;
import com.applyflow.analytics_service.enums.ComparisonSkillStatus;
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
public class ComparisonSkillMatchDTO {

    private String skill;
    private String normalizedSkill;
    private ComparisonSkillStatus status;
    private ComparisonSkillImportance importance;
    private String evidence;
    private String suggestion;
}