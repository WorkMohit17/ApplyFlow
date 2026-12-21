package com.applyflow.analytics_service.dtos.request;

import com.applyflow.analytics_service.enums.EmploymentType;
import com.applyflow.analytics_service.enums.WorkMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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
public class JobMetadataQueryRequest {

    @Size(max = 150, message = "Company name must not exceed 150 characters")
    private String companyName;

    @Size(max = 150, message = "Location must not exceed 150 characters")
    private String location;

    private WorkMode workMode;

    private EmploymentType employmentType;

    @Min(value = 0, message = "Page index must not be negative")
    @Builder.Default
    private int page = 0;

    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size must not exceed 100")
    @Builder.Default
    private int size = 20;
}