package com.applyflow.profile_service.dtos.request;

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
public class ProjectRequest {

    private Long id;

    @NotBlank(message = "Project name is required")
    @Size(max = 150, message = "Project name must not exceed 150 characters")
    private String name;

    private String description;

    private List<@NotBlank @Size(max = 100) String> techStack;

    private List<@NotBlank String> extractedBullets;

    @Size(max = 512, message = "Project URL must not exceed 512 characters")
    private String projectUrl;

    private LocalDateTime startDate;

    private LocalDateTime endDate;
}