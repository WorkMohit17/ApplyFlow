package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.dtos.events.ResumeExtractionCompletedEventDTO;
import com.applyflow.profile_service.dtos.events.ResumeExtractionFailedEventDTO;
import com.applyflow.profile_service.dtos.events.ResumeExtractionStartedEventDTO;
import com.applyflow.profile_service.entities.CandidateProfileEntity;
import com.applyflow.profile_service.entities.ResumeEntity;
import com.applyflow.profile_service.enums.ParsingStatus;
import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.exceptions.ResourceNotFoundException;
import com.applyflow.profile_service.mappers.ProfileMapper;
import com.applyflow.profile_service.repositories.CandidateProfileRepository;
import com.applyflow.profile_service.repositories.ResumeRepository;
import com.applyflow.profile_service.services.ProfileExtractionService;
import com.applyflow.profile_service.services.QuotaReservationClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileExtractionServiceImpl implements ProfileExtractionService {

    private static final String QUOTA_STATUS_CAPTURED = "CAPTURED";
    private static final String QUOTA_STATUS_RELEASED = "RELEASED";

    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final ProfileMapper profileMapper;
    private final QuotaReservationClient quotaReservationClient;

    @Override
    @Transactional
    public void processExtractionStarted(ResumeExtractionStartedEventDTO event, String topic) {
        if (event == null || event.getResumeId() == null || event.getUserId() == null) {
            throw new BadRequestException("Invalid started event payload received from topic=" + topic);
        }

        ResumeEntity resume = findResumeOrThrow(event.getResumeId(), event.getUserId());

        if (resume.getParsingStatus() == ParsingStatus.COMPLETED
                || resume.getParsingStatus() == ParsingStatus.FAILED) {
            log.info("Ignoring stale started event for resumeId={} userId={} currentStatus={}",
                    resume.getId(), resume.getUserId(), resume.getParsingStatus());
            return;
        }

        resume.setParsingStatus(ParsingStatus.PROCESSING);
        if (event.getAttemptNumber() != null && event.getAttemptNumber() > 0) {
            resume.setAttemptCount(event.getAttemptNumber());
        }

        resumeRepository.save(resume);
        log.info("Marked resumeId={} userId={} as PROCESSING (attempt={})",
                resume.getId(), resume.getUserId(), resume.getAttemptCount());
    }

    @Override
    @Transactional
    public void processExtractionResult(ResumeExtractionCompletedEventDTO event, String topic) {
        if (event == null
                || event.getResumeId() == null
                || event.getUserId() == null
                || event.getExtractedProfile() == null) {
            throw new BadRequestException("Invalid completed event payload received from topic=" + topic);
        }

        ResumeEntity resume = findResumeOrThrow(event.getResumeId(), event.getUserId());

        if (resume.getParsingStatus() == ParsingStatus.COMPLETED) {
            log.info("Resume id={} userId={} is already COMPLETED; skipping duplicate extraction result",
                    resume.getId(), resume.getUserId());
            return;
        }

        CandidateProfileEntity profile = resume.getProfile();
        if (profile == null) {
            boolean hasActiveProfile = candidateProfileRepository.existsByUserIdAndIsActiveTrue(event.getUserId());
            profile = new CandidateProfileEntity();
            profile.setUserId(event.getUserId());
            profile.setIsActive(!hasActiveProfile);
            resume.setProfile(profile);
        }

        profileMapper.populateFromExtractedProfile(event.getExtractedProfile(), profile);

        resume.setParsingStatus(ParsingStatus.COMPLETED);
        resume.setQuotaReservationStatus(QUOTA_STATUS_CAPTURED);
        resume.setErrorMessage(null);

        resumeRepository.save(resume);

        Long userId = resume.getUserId();
        Long resumeId = resume.getId();
        String reservationKey = resolveReservationKey(event.getQuotaReservationKey(), resume);
        runAfterCommit(() -> quotaReservationClient.captureExtractionCreditSilently(userId, resumeId, reservationKey));

        log.info("Populated candidate profile id={} for resumeId={} userId={} (completenessScore={})",
                profile.getId(), resumeId, userId, profile.getCompletenessScore());
    }

    @Override
    @Transactional
    public void processExtractionFailure(ResumeExtractionFailedEventDTO event, String topic) {
        if (event == null || event.getResumeId() == null || event.getUserId() == null) {
            throw new BadRequestException("Invalid failed event payload received from topic=" + topic);
        }

        ResumeEntity resume = findResumeOrThrow(event.getResumeId(), event.getUserId());

        if (resume.getParsingStatus() == ParsingStatus.COMPLETED
                || resume.getParsingStatus() == ParsingStatus.FAILED) {
            log.info("Ignoring failed event for resumeId={} userId={} in terminal status={}",
                    resume.getId(), resume.getUserId(), resume.getParsingStatus());
            return;
        }

        if (event.getAttemptNumber() != null && event.getAttemptNumber() > 0) {
            resume.setAttemptCount(event.getAttemptNumber());
        }

        String formattedError = formatErrorMessage(event.getErrorCode(), event.getErrorMessage());
        resume.setErrorMessage(formattedError);

        if (Boolean.TRUE.equals(event.getRetryable())) {
            resume.setParsingStatus(ParsingStatus.PROCESSING);
            resumeRepository.save(resume);
            log.warn("Retryable extraction failure for resumeId={} userId={} attempt={}: {}",
                    resume.getId(), resume.getUserId(), resume.getAttemptCount(), formattedError);
            return;
        }

        resume.setParsingStatus(ParsingStatus.FAILED);
        resume.setQuotaReservationStatus(QUOTA_STATUS_RELEASED);
        resumeRepository.save(resume);

        Long userId = resume.getUserId();
        Long resumeId = resume.getId();
        String reservationKey = resolveReservationKey(event.getQuotaReservationKey(), resume);
        runAfterCommit(() -> quotaReservationClient.releaseExtractionCreditSilently(userId, resumeId, reservationKey));

        log.error("Terminal extraction failure for resumeId={} userId={} reservationKey={}: {}",
                resumeId, userId, reservationKey, formattedError);
    }

    private String resolveReservationKey(String eventKey, ResumeEntity resume) {
        if (eventKey != null && !eventKey.isBlank()) {
            return eventKey.trim();
        }
        return "resv_resume_" + resume.getUserId() + "_" + resume.getId() + "_" + resume.getAttemptCount();
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private ResumeEntity findResumeOrThrow(Long resumeId, Long userId) {
        return resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Resume not found for resumeId=" + resumeId + " and userId=" + userId
                ));
    }

    private String formatErrorMessage(String errorCode, String errorMessage) {
        String message = Objects.toString(errorMessage, "Resume extraction failed");
        if (errorCode != null && !errorCode.isBlank()) {
            return "[" + errorCode.trim() + "] " + message;
        }
        return message;
    }
}