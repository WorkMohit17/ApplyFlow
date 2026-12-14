package com.applyflow.profile_service.dtos.response;

import com.applyflow.profile_service.enums.ParsingStatus;
import com.applyflow.profile_service.enums.ResumeFileType;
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
public class ResumeUploadResponse {

    private Long resumeId;
    private Long profileId;
    private String fileName;
    private ResumeFileType fileType;
    private Long fileSize;
    private String sha256;
    private ParsingStatus parsingStatus;
    private String quotaReservationStatus;
    private boolean deduplicated;
    private LocalDateTime createdAt;
}