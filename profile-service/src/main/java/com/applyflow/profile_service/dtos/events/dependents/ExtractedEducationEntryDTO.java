package com.applyflow.profile_service.dtos.events.dependents;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExtractedEducationEntryDTO {

    private String degree;
    private String field;
    private String institution;
    private BigDecimal cgpa;
    private BigDecimal percentage;
    private BigDecimal scale;
    private Integer startYear;
    private Integer endYear;
}