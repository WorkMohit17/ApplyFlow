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
public class LocationStatsResponse {

    private Long id;
    private String location;
    private int jobCount;
    private LocalDateTime updatedAt;
}