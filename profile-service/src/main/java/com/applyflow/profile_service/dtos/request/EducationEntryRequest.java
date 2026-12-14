package com.applyflow.profile_service.dtos.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EducationEntryRequest {

    private Long id;

    @NotBlank(message = "Degree is required")
    @Size(max = 150, message = "Degree must not exceed 150 characters")
    private String degree;

    @Size(max = 150, message = "Field of study must not exceed 150 characters")
    private String field;

    @NotBlank(message = "Institution is required")
    @Size(max = 200, message = "Institution must not exceed 200 characters")
    private String institution;

    @DecimalMin(value = "0.00", message = "CGPA cannot be negative")
    private BigDecimal cgpa;

    @DecimalMin(value = "0.00", message = "Percentage cannot be negative")
    private BigDecimal percentage;

    @DecimalMin(value = "0.00", message = "Scale cannot be negative")
    private BigDecimal scale;

    private LocalDateTime startYear;

    private LocalDateTime endYear;
}