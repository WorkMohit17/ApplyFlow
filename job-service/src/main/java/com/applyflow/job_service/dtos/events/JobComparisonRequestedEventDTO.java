package com.applyflow.job_service.dtos.events;

import com.applyflow.job_service.dtos.events.dependents.ComparisonJobSnapshotDTO;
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
public class JobComparisonRequestedEventDTO {

    private Long userId;
    private Long comparisonId;
    private Long profileId;
    private Long resumeId;
    private Long jobPostingId;
    private String quotaReservationKey;
    private Long attemptNumber;
    private ComparisonJobSnapshotDTO jobPosting;
}