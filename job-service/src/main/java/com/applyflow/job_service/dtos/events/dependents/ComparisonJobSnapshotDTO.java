package com.applyflow.job_service.dtos.events.dependents;

import com.applyflow.job_service.enums.EmploymentType;
import com.applyflow.job_service.enums.WorkMode;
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
public class ComparisonJobSnapshotDTO {

    private String title;
    private String companyName;
    private WorkMode workMode;
    private EmploymentType employmentType;
    private Integer experienceMin;
    private Integer experienceMax;
    private String description;
    private List<ExtractedJobSkillDTO> skills;
}