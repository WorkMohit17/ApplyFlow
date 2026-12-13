package com.applyflow.profile_service.dtos.response;

import com.applyflow.profile_service.enums.ParsingStatus;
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
public class ResumeStatusResponse {

    private Long resumeId;
    private Long profileId;
    private ParsingStatus parsingStatus;
    private String quotaReservationStatus;
    private int attemptCount;
    private String errorMessage;
    private LocalDateTime updatedAt;
}