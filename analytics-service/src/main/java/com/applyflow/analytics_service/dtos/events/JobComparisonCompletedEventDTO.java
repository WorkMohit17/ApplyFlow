package com.applyflow.analytics_service.dtos.events;

import com.applyflow.analytics_service.dtos.events.dependents.AiUsageDTO;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class JobComparisonCompletedEventDTO {

    private Long userId;
    private Long comparisonId;
    private Long profileId;
    private Long resumeId;
    private Long jobPostingId;
    private String quotaReservationKey;
    private String provider;
    private String modelName;
    private String promptVersion;
    private BigDecimal matchPercentage;
    private Long matchSkillCount;
    private Long missingSkillCount;
    private Map<String, Object> comparisonReport;
    private AiUsageDTO usage;
}