package com.applyflow.job_service.dtos.events.dependents;

import com.applyflow.job_service.enums.SkillImportance;
import com.applyflow.job_service.enums.SkillType;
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
public class ExtractedJobSkillDTO {

    private String name;
    private String slug;
    private SkillType skillType;
    private SkillImportance skillImportance;
}