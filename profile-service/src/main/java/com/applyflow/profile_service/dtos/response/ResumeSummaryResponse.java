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
public class ResumeSummaryResponse {

    private Long id;
    private Long userId;
    private Long profileId;
    private Boolean isActiveProfile;
    private String fileName;
    private ResumeFileType fileType;
    private Long fileSize;
    private ParsingStatus parsingStatus;
    private Integer completenessScore;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}