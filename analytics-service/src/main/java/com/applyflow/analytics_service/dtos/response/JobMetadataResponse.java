package com.applyflow.analytics_service.dtos.response;

import com.applyflow.analytics_service.enums.EmploymentType;
import com.applyflow.analytics_service.enums.WorkMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobMetadataResponse {

    private Long jobPostingId;
    private String title;
    private String companyName;
    private String location;
    private WorkMode workMode;
    private EmploymentType employmentType;
    private LocalDateTime updatedAt;
}