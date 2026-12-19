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
public class MissingSkillStatsResponse {

    private Long id;
    private String normalizedSkill;
    private String skillName;
    private String category;
    private int missingCount;
    private int highImportanceCount;
    private LocalDateTime updatedAt;
}