package com.applyflow.profile_service.dtos.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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
public class ProfileUpdateRequest {

    private Boolean isActive;

    @Size(max = 100, message = "Full name must not exceed 100 characters")
    private String fullName;

    @Email(message = "Invalid email format")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

    @Size(max = 30, message = "Phone number must not exceed 30 characters")
    private String phoneNumber;

    @Size(max = 150, message = "Location must not exceed 150 characters")
    private String location;

    @Size(max = 255, message = "Headline must not exceed 255 characters")
    private String headline;

    private String summary;

    @Min(value = 0, message = "Total experience months cannot be negative")
    private Integer totalExperienceMonths;

    @Valid
    private List<ProfileSkillRequest> skills;

    @Valid
    private List<ExperienceEntryRequest> experiences;

    @Valid
    private List<EducationEntryRequest> educations;

    @Valid
    private List<ProjectRequest> projects;

    @Valid
    private List<CertificationRequest> certifications;
}