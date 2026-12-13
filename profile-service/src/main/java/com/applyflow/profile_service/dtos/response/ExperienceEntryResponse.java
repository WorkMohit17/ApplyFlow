package com.applyflow.profile_service.dtos.response;

import com.applyflow.profile_service.enums.EmploymentType;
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
public class ExperienceEntryResponse {

    private Long id;
    private String companyName;
    private String jobTitle;
    private EmploymentType employmentType;
    private String location;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private Boolean isCurrent;
    private String description;
    private List<String> extractedSkills;
}