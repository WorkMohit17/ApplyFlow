package com.applyflow.analytics_service.dtos.events.dependents;

import com.applyflow.analytics_service.enums.EmploymentType;
import com.applyflow.analytics_service.enums.WorkMode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExtractedJobPostingDTO {

    private String companyName;
    private String companyDomain;
    private String title;
    private String location;
    private WorkMode workMode;
    private EmploymentType employmentType;
    private Integer experienceMin;
    private Integer experienceMax;
    private BigDecimal salaryMin;
    private BigDecimal salaryMax;
    private String salaryCurrency;
    private String description;
    private String sourceDomain;
    private LocalDateTime postedAt;

    @Builder.Default
    private List<ExtractedJobSkillDTO> skills = new ArrayList<>();
}