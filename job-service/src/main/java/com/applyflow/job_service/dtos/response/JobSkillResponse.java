package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.SkillImportance;
import com.applyflow.job_service.enums.SkillType;

public record JobSkillResponse(
        Long id,
        Long skillId,
        String name,
        String slug,
        SkillType skillType,
        SkillImportance skillImportance
) {
}