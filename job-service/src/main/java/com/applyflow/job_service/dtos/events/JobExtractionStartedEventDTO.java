package com.applyflow.job_service.dtos.events;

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
public class JobExtractionStartedEventDTO {

    private Long userId;
    private Long captureId;
    private Long jobPostingId;
    private String quotaReservationKey;
    private Integer attemptNumber;
    private String provider;
    private String modelName;
    private String startedAt;
}