package com.applyflow.profile_service.mappers;

import com.applyflow.profile_service.dtos.events.ResumeExtractionRequestedEventDTO;
import com.applyflow.profile_service.dtos.response.ResumeFileDownload;
import com.applyflow.profile_service.dtos.response.ResumeStatusResponse;
import com.applyflow.profile_service.dtos.response.ResumeSummaryResponse;
import com.applyflow.profile_service.dtos.response.ResumeUploadResponse;
import com.applyflow.profile_service.entities.CandidateProfileEntity;
import com.applyflow.profile_service.entities.ResumeEntity;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class ResumeMapper {

    public ResumeUploadResponse toUploadResponse(ResumeEntity resume, boolean deduplicated) {
        if (resume == null) {
            return null;
        }

        CandidateProfileEntity profile = resume.getProfile();

        return ResumeUploadResponse.builder()
                .resumeId(resume.getId())
                .profileId(profile != null ? profile.getId() : null)
                .fileName(resume.getFileName())
                .fileType(resume.getFileType())
                .fileSize(resume.getFileSize())
                .sha256(resume.getSha254())
                .parsingStatus(resume.getParsingStatus())
                .quotaReservationStatus(resume.getQuotaReservationStatus())
                .deduplicated(deduplicated)
                .createdAt(resume.getCreatedAt())
                .build();
    }

    public ResumeStatusResponse toStatusResponse(ResumeEntity resume) {
        if (resume == null) {
            return null;
        }

        CandidateProfileEntity profile = resume.getProfile();

        return ResumeStatusResponse.builder()
                .resumeId(resume.getId())
                .profileId(profile != null ? profile.getId() : null)
                .parsingStatus(resume.getParsingStatus())
                .quotaReservationStatus(resume.getQuotaReservationStatus())
                .attemptCount(resume.getAttemptCount())
                .errorMessage(resume.getErrorMessage())
                .updatedAt(resume.getUpdatedAt())
                .build();
    }

    public ResumeSummaryResponse toSummaryResponse(ResumeEntity resume) {
        if (resume == null) {
            return null;
        }

        CandidateProfileEntity profile = resume.getProfile();

        return ResumeSummaryResponse.builder()
                .id(resume.getId())
                .userId(resume.getUserId())
                .profileId(profile != null ? profile.getId() : null)
                .isActiveProfile(profile != null ? profile.getIsActive() : Boolean.FALSE)
                .fileName(resume.getFileName())
                .fileType(resume.getFileType())
                .fileSize(resume.getFileSize())
                .parsingStatus(resume.getParsingStatus())
                .completenessScore(profile != null ? profile.getCompletenessScore() : 0)
                .createdAt(resume.getCreatedAt())
                .updatedAt(resume.getUpdatedAt())
                .build();
    }

    public ResumeExtractionRequestedEventDTO toExtractionRequestedEvent(
            ResumeEntity resume,
            String quotaReservationKey
    ) {
        if (resume == null) {
            return null;
        }

        return ResumeExtractionRequestedEventDTO.builder()
                .userId(resume.getUserId())
                .resumeId(resume.getId())
                .storageKey(resume.getStorageKey())
                .fileType(resume.getFileType())
                .sha256(resume.getSha254())
                .quotaReservationKey(quotaReservationKey)
                .attemptNumber(resume.getAttemptCount())
                .build();
    }

    public ResumeFileDownload toFileDownload(ResumeEntity resume, String contentType, Resource resource) {
        if (resume == null) {
            return null;
        }

        return ResumeFileDownload.builder()
                .fileName(resume.getFileName())
                .contentType(contentType)
                .fileSize(resume.getFileSize())
                .resource(resource)
                .build();
    }
}