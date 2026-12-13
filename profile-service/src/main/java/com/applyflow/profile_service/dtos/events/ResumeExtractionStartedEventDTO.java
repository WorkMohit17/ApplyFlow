package com.applyflow.profile_service.dtos.events;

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
public class ResumeExtractionStartedEventDTO {

    private Long userId;
    private Long resumeId;
    private String quotaReservationKey;
    private Integer attemptNumber;
    private String provider;
    private String modelName;
    private String startedAt;
}