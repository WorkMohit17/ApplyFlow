package com.applyflow.profile_service.dtos.events;

import com.applyflow.profile_service.dtos.events.dependents.ExtractedProfileDTO;
import com.applyflow.profile_service.dtos.events.dependents.ExtractionUsageDTO;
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
public class ResumeExtractionCompletedEventDTO {

    private Long userId;
    private Long resumeId;
    private String quotaReservationKey;
    private String provider;
    private String modelName;
    private String promptVersion;
    private BigDecimal confidenceScore;
    private String contentHash;
    private ExtractedProfileDTO extractedProfile;
    private ExtractionUsageDTO usage;
}