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
public class RequestedSkillStatsResponse {

    private Long id;
    private String normalizedSkill;
    private String skillName;
    private String category;
    private int requestCount;
    private int requiredCount;
    private int preferredCount;
    private LocalDateTime updatedAt;
}