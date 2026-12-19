package com.applyflow.analytics_service.dtos.events;

import com.applyflow.analytics_service.dtos.events.dependents.AiUsageDTO;
import com.applyflow.analytics_service.dtos.events.dependents.ExtractedJobPostingDTO;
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
public class JobExtractionCompletedEventDTO {

    private Long userId;
    private Long captureId;
    private Long jobPostingId;
    private String quotaReservationKey;
    private String provider;
    private String modelName;
    private String promptVersion;
    private BigDecimal confidenceScore;
    private String contentHash;
    private ExtractedJobPostingDTO extractedJob;
    private Map<String, Object> rawExtractedJson;
    private AiUsageDTO usage;
}