package com.applyflow.profile_service.dtos.response;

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
public class EducationEntryResponse {

    private Long id;
    private String degree;
    private String field;
    private String institution;
    private BigDecimal cgpa;
    private BigDecimal percentage;
    private BigDecimal scale;
    private LocalDateTime startYear;
    private LocalDateTime endYear;
}