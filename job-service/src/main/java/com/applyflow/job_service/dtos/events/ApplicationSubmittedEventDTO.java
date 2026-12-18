package com.applyflow.job_service.dtos.events;

import com.applyflow.job_service.enums.ApplicationStatus;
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
public class ApplicationSubmittedEventDTO {

    private Long userId;
    private Long applicationId;
    private Long savedJobId;
    private Long jobPostingId;
    private Long profileId;
    private Long resumeId;
    private String selectedResumeName;
    private String jobTitle;
    private String jobUrl;
    private String companyName;
    private ApplicationStatus status;
    private String appliedAt;
}