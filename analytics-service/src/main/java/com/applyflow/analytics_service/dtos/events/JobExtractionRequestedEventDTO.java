package com.applyflow.analytics_service.dtos.events;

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
public class JobExtractionRequestedEventDTO {

    private Long userId;
    private Long captureId;
    private Long jobPostingId;
    private String pageUrl;
    private String canonicalUrl;
    private String urlHash;
    private String rawText;
    private String rawTextHash;
    private String sourceDomain;
    private String quotaReservationKey;
    private Integer attemptNumber;
}