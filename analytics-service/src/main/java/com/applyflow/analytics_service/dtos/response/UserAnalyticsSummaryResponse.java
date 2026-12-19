package com.applyflow.analytics_service.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserAnalyticsSummaryResponse {

    private Long userId;
    private int totalJobsDetected;
    private int totalSavedJobs;
    private int totalJobComparisons;
    private int totalApplicationSelected;
    private int totalApplicationSubmitted;
    private LocalDateTime updatedAt;
}