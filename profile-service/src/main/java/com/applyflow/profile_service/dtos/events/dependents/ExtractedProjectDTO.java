package com.applyflow.profile_service.dtos.events.dependents;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExtractedProjectDTO {

    private String name;
    private String description;
    private List<String> techStack;
    private List<String> extractedBullets;
    private String projectUrl;
    private LocalDate startDate;
    private LocalDate endDate;
}