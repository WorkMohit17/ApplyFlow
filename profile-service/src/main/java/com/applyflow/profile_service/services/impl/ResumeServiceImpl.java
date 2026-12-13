package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.dtos.events.ResumeExtractionRequestedEventDTO;
import com.applyflow.profile_service.dtos.response.ResumeFileDownload;
import com.applyflow.profile_service.dtos.response.ResumeStatusResponse;
import com.applyflow.profile_service.dtos.response.ResumeSummaryResponse;
import com.applyflow.profile_service.dtos.response.ResumeUploadResponse;
import com.applyflow.profile_service.entities.CandidateProfileEntity;
import com.applyflow.profile_service.entities.ResumeEntity;
import com.applyflow.profile_service.enums.ParsingStatus;
import com.applyflow.profile_service.enums.ResumeFileType;
import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.exceptions.ResourceNotFoundException;
import com.applyflow.profile_service.mappers.ResumeMapper;
import com.applyflow.profile_service.repositories.CandidateProfileRepository;
import com.applyflow.profile_service.repositories.ResumeRepository;
import com.applyflow.profile_service.services.ProfileEventPublisher;
import com.applyflow.profile_service.services.QuotaReservationClient;
import com.applyflow.profile_service.services.ResumeService;
import com.applyflow.profile_service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeServiceImpl implements ResumeService {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";
    private static final String QUOTA_STATUS_PENDING = "PENDING";
    private static final String QUOTA_STATUS_RESERVED = "RESERVED";

    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final ResumeMapper resumeMapper;
    private final FileStorageService fileStorageService;
    private final QuotaReservationClient quotaReservationClient;
    private final ProfileEventPublisher profileEventPublisher;

    @Value("${app.resume.max-size-bytes:5242880}")
    private long maxResumeSizeBytes;

    @Override
    @Transactional
    public ResumeUploadResponse uploadResume(Long userId, MultipartFile file) {
        validateUserId(userId);
        byte[] fileBytes = readAndValidateFile(file);

        String originalFileName = resolveOriginalFileName(file);
        ResumeFileType fileType = resolveFileType(originalFileName, file.getContentType());
        String sha256 = computeSha256(fileBytes);

        // Return existing non-failed resume if identical SHA-256 was already uploaded by this user
        Optional<ResumeEntity> existingDuplicate = resumeRepository
                .findFirstByUserIdAndSha254AndParsingStatusNotOrderByCreatedAtDesc(
                        userId,
                        sha256,
                        ParsingStatus.FAILED
                );

        if (existingDuplicate.isPresent()) {
            ResumeEntity duplicate = existingDuplicate.get();
            log.info("Deduplicated resume upload for userId={}, existingResumeId={}, sha256={}",
                    userId, duplicate.getId(), sha256);
            return resumeMapper.toUploadResponse(duplicate, true);
        }

        String storageKey = buildStorageKey(userId, originalFileName);
        fileStorageService.upload(file, storageKey);

        try {
            boolean hasActiveProfile = candidateProfileRepository.existsByUserIdAndIsActiveTrue(userId);

            ResumeEntity resume = new ResumeEntity();
            resume.setUserId(userId);
            resume.setFileName(originalFileName);
            resume.setStorageKey(storageKey);
            resume.setFileType(fileType);
            resume.setFileSize((long) fileBytes.length);
            resume.setSha254(sha256);
            resume.setParsingStatus(ParsingStatus.PENDING);
            resume.setQuotaReservationStatus(QUOTA_STATUS_PENDING);
            resume.setAttemptCount(1);

            CandidateProfileEntity initialProfile = new CandidateProfileEntity();
            initialProfile.setUserId(userId);
            initialProfile.setIsActive(!hasActiveProfile);
            initialProfile.setTotalExperienceMonths(0);
            initialProfile.setCompletenessScore(0);

            resume.setProfile(initialProfile);

            ResumeEntity savedResume = resumeRepository.saveAndFlush(resume);

            String quotaReservationKey = buildQuotaReservationKey(
                    userId,
                    savedResume.getId(),
                    savedResume.getAttemptCount()
            );

            quotaReservationClient.reserveExtractionCredit(
                    userId,
                    savedResume.getId(),
                    quotaReservationKey
            );

            savedResume.setQuotaReservationStatus(QUOTA_STATUS_RESERVED);
            savedResume = resumeRepository.save(savedResume);

            ResumeExtractionRequestedEventDTO eventPayload =
                    resumeMapper.toExtractionRequestedEvent(savedResume, quotaReservationKey);
            String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);

            publishExtractionRequestedAfterCommit(eventPayload, correlationId, storageKey, quotaReservationKey);

            log.info("Uploaded resumeId={} for userId={}, storageKey={}, reservationKey={}",
                    savedResume.getId(), userId, storageKey, quotaReservationKey);

            return resumeMapper.toUploadResponse(savedResume, false);
        } catch (RuntimeException ex) {
            safelyDeleteMinioObject(storageKey);
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeStatusResponse getResumeStatus(Long userId, Long resumeId) {
        validateUserId(userId);
        ResumeEntity resume = findOwnedResume(userId, resumeId);
        return resumeMapper.toStatusResponse(resume);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeFileDownload downloadResumeFile(Long userId, Long resumeId) {
        validateUserId(userId);
        ResumeEntity resume = findOwnedResume(userId, resumeId);

        InputStream inputStream = fileStorageService.download(resume.getStorageKey());
        Resource resource = new InputStreamResource(inputStream);
        String contentType = resolveMimeType(resume.getFileType());

        return resumeMapper.toFileDownload(resume, contentType, resource);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResumeSummaryResponse> getAllResumes(Long userId) {
        validateUserId(userId);
        return resumeRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(resumeMapper::toSummaryResponse)
                .toList();
    }

    private void publishExtractionRequestedAfterCommit(
            ResumeExtractionRequestedEventDTO eventPayload,
            String correlationId,
            String storageKey,
            String quotaReservationKey
    ) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    profileEventPublisher.publishResumeExtractionRequested(eventPayload, correlationId);
                }

                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        safelyDeleteMinioObject(storageKey);
                        safelyReleaseQuota(eventPayload.getUserId(), eventPayload.getResumeId(), quotaReservationKey);
                    }
                }
            });
        } else {
            profileEventPublisher.publishResumeExtractionRequested(eventPayload, correlationId);
        }
    }

    private ResumeEntity findOwnedResume(Long userId, Long resumeId) {
        if (resumeId == null || resumeId <= 0) {
            throw new BadRequestException("Valid resumeId is required.");
        }
        return resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Resume not found for resumeId=" + resumeId + " and userId=" + userId
                ));
    }

    private byte[] readAndValidateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Resume file must not be empty.");
        }
        if (file.getSize() > maxResumeSizeBytes) {
            throw new BadRequestException(
                    "Resume file exceeds maximum allowed size of " + (maxResumeSizeBytes / (1024 * 1024)) + " MB."
            );
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read uploaded resume file.");
        }
    }

    private String resolveOriginalFileName(MultipartFile file) {
        String rawName = file.getOriginalFilename();
        if (rawName == null || rawName.isBlank()) {
            return "resume.pdf";
        }
        String baseName = rawName.replace("\\", "/");
        int lastSlash = baseName.lastIndexOf('/');
        if (lastSlash >= 0) {
            baseName = baseName.substring(lastSlash + 1);
        }
        return baseName.trim();
    }

    private ResumeFileType resolveFileType(String fileName, String contentType) {
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        String lowerMime = contentType != null ? contentType.toLowerCase(Locale.ROOT) : "";

        if (lowerName.endsWith(".pdf") || "application/pdf".equals(lowerMime)) {
            return ResumeFileType.PDF;
        }
        if (lowerName.endsWith(".docx")
                || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equals(lowerMime)) {
            return ResumeFileType.DOCX;
        }
        throw new BadRequestException("Unsupported resume format. Only PDF and DOCX files are allowed.");
    }

    private String resolveMimeType(ResumeFileType fileType) {
        if (fileType == ResumeFileType.DOCX) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        return "application/pdf";
    }

    private String buildStorageKey(Long userId, String fileName) {
        LocalDateTime now = LocalDateTime.now();
        String sanitized = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String uniquePrefix = UUID.randomUUID().toString().substring(0, 8);
        return String.format(
                "resumes/%d/%d/%02d/%s_%s",
                userId,
                now.getYear(),
                now.getMonthValue(),
                uniquePrefix,
                sanitized
        );
    }

    private String buildQuotaReservationKey(Long userId, Long resumeId, int attemptNumber) {
        return "resv_resume_" + userId + "_" + resumeId + "_" + attemptNumber;
    }

    private String computeSha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available.", ex);
        }
    }

    private void safelyDeleteMinioObject(String storageKey) {
        try {
            fileStorageService.delete(storageKey);
        } catch (Exception ex) {
            log.warn("Failed to cleanup MinIO object storageKey={} after rollback: {}", storageKey, ex.getMessage());
        }
    }

    private void safelyReleaseQuota(Long userId, Long resumeId, String quotaReservationKey) {
        try {
            quotaReservationClient.releaseExtractionCredit(userId, resumeId, quotaReservationKey);
        } catch (Exception ex) {
            log.warn("Failed to release quota reservationKey={} after rollback: {}", quotaReservationKey, ex.getMessage());
        }
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new BadRequestException("Valid authenticated userId is required.");
        }
    }
}