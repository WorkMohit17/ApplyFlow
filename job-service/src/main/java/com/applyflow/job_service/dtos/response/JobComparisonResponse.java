package com.applyflow.job_service.dtos.response;

import com.applyflow.job_service.enums.ComparisonStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

public record JobComparisonResponse(
        Long id,
        Long userId,
        Long profileId,
        Long resumeId,
        Long jobPostingId,
        ComparisonStatus status,
        BigDecimal matchPercentage,
        Long matchSkillCount,
        Long missingSkillCount,
        Map<String, Object> comparisonReport,
        Long attemptCount,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}