package com.applyflow.profile_service.dtos.events;

import com.applyflow.profile_service.enums.ResumeFileType;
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
public class ResumeExtractionRequestedEventDTO {

    private Long userId;
    private Long resumeId;
    private String storageKey;
    private ResumeFileType fileType;
    private String sha256;
    private String quotaReservationKey;
    private Integer attemptNumber;
}