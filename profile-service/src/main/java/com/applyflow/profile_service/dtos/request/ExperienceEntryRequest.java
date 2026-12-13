package com.applyflow.profile_service.dtos.request;

import com.applyflow.profile_service.enums.EmploymentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
public class ExperienceEntryRequest {

    private Long id;

    @NotBlank(message = "Company name is required")
    @Size(max = 150, message = "Company name must not exceed 150 characters")
    private String companyName;

    @NotBlank(message = "Job title is required")
    @Size(max = 150, message = "Job title must not exceed 150 characters")
    private String jobTitle;

    private EmploymentType employmentType;

    @Size(max = 150, message = "Location must not exceed 150 characters")
    private String location;

    private LocalDateTime startDate;

    private LocalDateTime endDate;

    private Boolean isCurrent;

    private String description;

    private List<@NotBlank @Size(max = 100) String> extractedSkills;
}