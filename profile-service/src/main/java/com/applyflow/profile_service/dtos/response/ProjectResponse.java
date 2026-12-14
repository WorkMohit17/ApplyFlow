package com.applyflow.profile_service.dtos.response;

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
public class ProjectResponse {

    private Long id;
    private String name;
    private String description;
    private List<String> techStack;
    private List<String> extractedBullets;
    private String projectUrl;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
}