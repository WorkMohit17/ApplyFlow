package com.applyflow.job_service.services.impl;

import com.applyflow.job_service.billing.BillingServiceClient;
import com.applyflow.job_service.dtos.events.JobExtractionCompletedEventDTO;
import com.applyflow.job_service.dtos.events.JobExtractionFailedEventDTO;
import com.applyflow.job_service.dtos.events.JobExtractionStartedEventDTO;
import com.applyflow.job_service.dtos.events.dependents.ExtractedJobPostingDTO;
import com.applyflow.job_service.dtos.events.dependents.ExtractedJobSkillDTO;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionStartedEnvelope;
import com.applyflow.job_service.entities.CompanyEntity;
import com.applyflow.job_service.entities.JobCaptureEntity;
import com.applyflow.job_service.entities.JobPostingEntity;
import com.applyflow.job_service.entities.JobPostingSkillEntity;
import com.applyflow.job_service.entities.SkillEntity;
import com.applyflow.job_service.enums.ExtractionStatus;
import com.applyflow.job_service.enums.SkillImportance;
import com.applyflow.job_service.enums.SkillType;
import com.applyflow.job_service.exceptions.ResourceNotFoundException;
import com.applyflow.job_service.repositories.CompanyRepository;
import com.applyflow.job_service.repositories.JobCaptureRepository;
import com.applyflow.job_service.repositories.JobPostingRepository;
import com.applyflow.job_service.repositories.SkillRepository;
import com.applyflow.job_service.services.JobExtractionService;
import com.applyflow.job_service.utils.JobCaptureNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobExtractionServiceImpl implements JobExtractionService {

    private static final int MAX_COMPANY_NAME_LENGTH = 150;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_LOCATION_LENGTH = 150;
    private static final int MAX_CURRENCY_LENGTH = 10;
    private static final int MAX_SKILL_NAME_LENGTH = 100;
    private static final int MAX_SKILL_SLUG_LENGTH = 120;

    private final JobPostingRepository jobPostingRepository;
    private final JobCaptureRepository jobCaptureRepository;
    private final CompanyRepository companyRepository;
    private final SkillRepository skillRepository;
    private final BillingServiceClient billingServiceClient;
    private final JobCaptureNormalizer normalizer;

    @Override
    @Transactional
    public void processExtractionStarted(JobExtractionStartedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null || envelope.getData().getJobPostingId() == null) {
            throw new IllegalArgumentException("Invalid job extraction started event payload on topic: " + topic);
        }

        JobExtractionStartedEventDTO event = envelope.getData();
        JobPostingEntity posting = findJobPostingOrThrow(event.getJobPostingId());

        if (isTerminalStatus(posting.getExtractionStatus())) {
            log.info("Ignoring stale extraction started event [eventId={}, jobPostingId={}, currentStatus={}]",
                    envelope.getEventId(), posting.getId(), posting.getExtractionStatus());
            return;
        }

        if (event.getAttemptNumber() != null && event.getAttemptNumber() < posting.getExtractionAttemptCount()) {
            log.info("Ignoring out-of-order extraction started event [jobPostingId={}, eventAttempt={}, currentAttempt={}]",
                    posting.getId(), event.getAttemptNumber(), posting.getExtractionAttemptCount());
            return;
        }

        posting.setExtractionStatus(ExtractionStatus.PROCESSING);
        if (event.getAttemptNumber() != null && event.getAttemptNumber() > 0) {
            posting.setExtractionAttemptCount(event.getAttemptNumber());
        }
        if (isNotBlank(event.getQuotaReservationKey())) {
            posting.setQuotaReservationKey(event.getQuotaReservationKey().trim());
        }

        jobPostingRepository.save(posting);
        updateCaptureStatus(event.getCaptureId(), posting.getId(), ExtractionStatus.PROCESSING);

        log.info("Marked job posting as PROCESSING [jobPostingId={}, captureId={}, attempt={}, provider={}, model={}]",
                posting.getId(), event.getCaptureId(), posting.getExtractionAttemptCount(),
                event.getProvider(), event.getModelName());
    }

    @Override
    @Transactional
    public void processExtractionResult(JobExtractionCompletedEnvelope envelope, String topic) {
        if (envelope == null
                || envelope.getData() == null
                || envelope.getData().getJobPostingId() == null
                || envelope.getData().getExtractedJob() == null) {
            throw new IllegalArgumentException("Invalid job extraction completed event payload on topic: " + topic);
        }

        JobExtractionCompletedEventDTO event = envelope.getData();
        JobPostingEntity posting = findJobPostingOrThrow(event.getJobPostingId());

        if (posting.getExtractionStatus() == ExtractionStatus.COMPLETED) {
            log.info("Job posting is already COMPLETED; skipping duplicate result [eventId={}, jobPostingId={}]",
                    envelope.getEventId(), posting.getId());
            return;
        }

        ExtractedJobPostingDTO extracted = event.getExtractedJob();

        CompanyEntity company = resolveOrCreateCompany(extracted);
        if (company != null) {
            posting.setCompany(company);
        }

        applyExtractedMetadata(posting, event, extracted);
        syncJobPostingSkills(posting, extracted.getSkills());

        posting.setExtractionStatus(ExtractionStatus.COMPLETED);
        posting.setExtractionErrorMessage(null);
        if (isNotBlank(event.getQuotaReservationKey())) {
            posting.setQuotaReservationKey(event.getQuotaReservationKey().trim());
        }

        jobPostingRepository.save(posting);
        updateCaptureStatus(event.getCaptureId(), posting.getId(), ExtractionStatus.COMPLETED);

        Long resolvedUserId = resolveUserId(event.getUserId(), event.getCaptureId(), posting.getId());
        String reservationKey = isNotBlank(event.getQuotaReservationKey())
                ? event.getQuotaReservationKey().trim()
                : posting.getQuotaReservationKey();
        Long postingId = posting.getId();

        if (resolvedUserId != null && isNotBlank(reservationKey)) {
            runAfterCommit(() -> billingServiceClient.captureQuotaSilently(resolvedUserId, reservationKey, postingId));
        }

        log.info("Completed job extraction [jobPostingId={}, company={}, skillCount={}, confidence={}]",
                postingId,
                company != null ? company.getName() : "N/A",
                posting.getJobPostingSkills().size(),
                event.getConfidenceScore());
    }

    @Override
    @Transactional
    public void processExtractionFailure(JobExtractionFailedEnvelope envelope, String topic) {
        if (envelope == null || envelope.getData() == null || envelope.getData().getJobPostingId() == null) {
            throw new IllegalArgumentException("Invalid job extraction failed event payload on topic: " + topic);
        }

        JobExtractionFailedEventDTO event = envelope.getData();
        JobPostingEntity posting = findJobPostingOrThrow(event.getJobPostingId());

        if (isTerminalStatus(posting.getExtractionStatus())) {
            log.info("Ignoring extraction failed event for posting in terminal state [eventId={}, jobPostingId={}, status={}]",
                    envelope.getEventId(), posting.getId(), posting.getExtractionStatus());
            return;
        }

        if (event.getAttemptNumber() != null && event.getAttemptNumber() > 0) {
            posting.setExtractionAttemptCount(event.getAttemptNumber());
        }

        String formattedError = formatErrorMessage(event.getErrorCode(), event.getErrorMessage());
        posting.setExtractionErrorMessage(formattedError);

        if (Boolean.TRUE.equals(event.getRetryable())) {
            posting.setExtractionStatus(ExtractionStatus.PROCESSING);
            jobPostingRepository.save(posting);

            log.warn("Retryable job extraction failure [jobPostingId={}, attempt={}, error={}]; awaiting retry",
                    posting.getId(), posting.getExtractionAttemptCount(), formattedError);
            return;
        }

        posting.setExtractionStatus(ExtractionStatus.FAILED);
        jobPostingRepository.save(posting);
        updateCaptureStatus(event.getCaptureId(), posting.getId(), ExtractionStatus.FAILED);

        Long resolvedUserId = resolveUserId(event.getUserId(), event.getCaptureId(), posting.getId());
        String reservationKey = isNotBlank(event.getQuotaReservationKey())
                ? event.getQuotaReservationKey().trim()
                : posting.getQuotaReservationKey();

        if (resolvedUserId != null && isNotBlank(reservationKey)) {
            runAfterCommit(() -> billingServiceClient.releaseOrRefundQuotaSilently(resolvedUserId, reservationKey));
        }

        log.error("Terminal job extraction failure [jobPostingId={}, userId={}, reservationKey={}, error={}]",
                posting.getId(), resolvedUserId, reservationKey, formattedError);
    }

    private Long resolveUserId(Long eventUserId, Long captureId, Long jobPostingId) {
        if (eventUserId != null && eventUserId > 0) {
            return eventUserId;
        }
        Optional<JobCaptureEntity> captureOpt = (captureId != null)
                ? jobCaptureRepository.findById(captureId)
                : jobCaptureRepository.findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId);
        return captureOpt.map(JobCaptureEntity::getUserId).orElse(null);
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

    private JobPostingEntity findJobPostingOrThrow(Long jobPostingId) {
        return jobPostingRepository.findById(jobPostingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job posting not found with id: " + jobPostingId));
    }

    private CompanyEntity resolveOrCreateCompany(ExtractedJobPostingDTO extracted) {
        String rawName = isNotBlank(extracted.getCompanyName()) ? extracted.getCompanyName().trim() : null;
        String normalizedDomain = normalizer.normalizeCompanyDomain(extracted.getCompanyDomain());

        if (rawName == null && normalizedDomain == null) {
            return null;
        }

        if (normalizedDomain != null) {
            Optional<CompanyEntity> existingByDomain = companyRepository.findFirstByDomainIgnoreCase(normalizedDomain);
            if (existingByDomain.isPresent()) {
                CompanyEntity existing = existingByDomain.get();
                if (!isNotBlank(existing.getName()) && rawName != null) {
                    existing.setName(truncate(rawName, MAX_COMPANY_NAME_LENGTH));
                    return companyRepository.save(existing);
                }
                return existing;
            }
        }

        String resolvedName = truncate(
                rawName != null ? rawName : normalizedDomain,
                MAX_COMPANY_NAME_LENGTH
        );

        CompanyEntity newCompany = new CompanyEntity();
        newCompany.setName(resolvedName);
        newCompany.setDomain(normalizedDomain);

        try {
            return companyRepository.save(newCompany);
        } catch (DataIntegrityViolationException ex) {
            if (normalizedDomain != null) {
                return companyRepository.findFirstByDomainIgnoreCase(normalizedDomain).orElseThrow(() -> ex);
            }
            throw ex;
        }
    }

    private void applyExtractedMetadata(
            JobPostingEntity posting,
            JobExtractionCompletedEventDTO event,
            ExtractedJobPostingDTO extracted
    ) {
        if (isNotBlank(extracted.getTitle())) {
            posting.setTitle(truncate(extracted.getTitle().trim(), MAX_TITLE_LENGTH));
        }
        if (isNotBlank(extracted.getLocation())) {
            posting.setLocation(truncate(extracted.getLocation().trim(), MAX_LOCATION_LENGTH));
        }
        if (extracted.getWorkMode() != null) {
            posting.setWorkMode(extracted.getWorkMode());
        }
        if (extracted.getEmploymentType() != null) {
            posting.setEmploymentType(extracted.getEmploymentType());
        }
        if (extracted.getExperienceMin() != null) {
            posting.setExperienceMin(extracted.getExperienceMin());
        }
        if (extracted.getExperienceMax() != null) {
            posting.setExperienceMax(extracted.getExperienceMax());
        }
        if (extracted.getSalaryMin() != null) {
            posting.setSalaryMin(extracted.getSalaryMin());
        }
        if (extracted.getSalaryMax() != null) {
            posting.setSalaryMax(extracted.getSalaryMax());
        }
        if (isNotBlank(extracted.getSalaryCurrency())) {
            posting.setSalaryCurrency(
                    truncate(extracted.getSalaryCurrency().trim().toUpperCase(Locale.ROOT), MAX_CURRENCY_LENGTH)
            );
        }
        if (isNotBlank(extracted.getDescription())) {
            posting.setDescription(extracted.getDescription().trim());
        }
        if (isNotBlank(extracted.getSourceDomain())) {
            posting.setSourceDomain(normalizer.resolveSourceDomain(extracted.getSourceDomain(), posting.getCanonicalUrl()));
        }
        if (extracted.getPostedAt() != null) {
            posting.setPostedAt(extracted.getPostedAt());
        }

        if (isNotBlank(event.getContentHash())) {
            posting.setContentHash(event.getContentHash().trim());
        } else if (isNotBlank(posting.getDescription())) {
            posting.setContentHash(normalizer.computeContentHash(posting.getDescription()));
        }

        posting.setExtractedJson(buildExtractedJsonPayload(event));
    }

    private Map<String, Object> buildExtractedJsonPayload(JobExtractionCompletedEventDTO event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (event.getRawExtractedJson() != null && !event.getRawExtractedJson().isEmpty()) {
            payload.putAll(event.getRawExtractedJson());
        } else {
            payload.put("extractedJob", event.getExtractedJob());
        }

        if (isNotBlank(event.getProvider())) {
            payload.putIfAbsent("provider", event.getProvider());
        }
        if (isNotBlank(event.getModelName())) {
            payload.putIfAbsent("modelName", event.getModelName());
        }
        if (isNotBlank(event.getPromptVersion())) {
            payload.putIfAbsent("promptVersion", event.getPromptVersion());
        }
        if (event.getConfidenceScore() != null) {
            payload.putIfAbsent("confidenceScore", event.getConfidenceScore());
        }
        if (event.getUsage() != null) {
            payload.putIfAbsent("usage", event.getUsage());
        }
        return payload;
    }

    private void syncJobPostingSkills(JobPostingEntity posting, List<ExtractedJobSkillDTO> extractedSkills) {
        posting.getJobPostingSkills().clear();

        if (extractedSkills == null || extractedSkills.isEmpty()) {
            return;
        }

        Map<String, ExtractedJobSkillDTO> uniqueSkillsBySlug = new LinkedHashMap<>();
        for (ExtractedJobSkillDTO skillDto : extractedSkills) {
            if (skillDto == null || !isNotBlank(skillDto.getName())) {
                continue;
            }
            String slug = resolveSkillSlug(skillDto);
            uniqueSkillsBySlug.putIfAbsent(slug, skillDto);
        }

        SkillType defaultSkillType = SkillType.values().length > 0 ? SkillType.values()[0] : null;
        SkillImportance defaultSkillImportance = SkillImportance.values().length > 0 ? SkillImportance.values()[0] : null;

        for (Map.Entry<String, ExtractedJobSkillDTO> entry : uniqueSkillsBySlug.entrySet()) {
            String slug = entry.getKey();
            ExtractedJobSkillDTO skillDto = entry.getValue();

            SkillEntity skill = resolveOrCreateSkill(skillDto.getName().trim(), slug);

            JobPostingSkillEntity postingSkill = new JobPostingSkillEntity();
            postingSkill.setSkill(skill);
            postingSkill.setSkillType(skillDto.getSkillType() != null ? skillDto.getSkillType() : defaultSkillType);
            postingSkill.setSkillImportance(
                    skillDto.getSkillImportance() != null ? skillDto.getSkillImportance() : defaultSkillImportance
            );

            posting.addJobPostingSkill(postingSkill);
        }
    }

    private String resolveSkillSlug(ExtractedJobSkillDTO skillDto) {
        String source = isNotBlank(skillDto.getSlug()) ? skillDto.getSlug() : skillDto.getName();
        return truncate(normalizer.toSkillSlug(source), MAX_SKILL_SLUG_LENGTH);
    }

    private SkillEntity resolveOrCreateSkill(String skillName, String slug) {
        return skillRepository.findBySlug(slug)
                .orElseGet(() -> {
                    SkillEntity newSkill = new SkillEntity();
                    newSkill.setName(truncate(skillName, MAX_SKILL_NAME_LENGTH));
                    newSkill.setSlug(slug);
                    try {
                        return skillRepository.save(newSkill);
                    } catch (DataIntegrityViolationException ex) {
                        return skillRepository.findBySlug(slug).orElseThrow(() -> ex);
                    }
                });
    }

    private void updateCaptureStatus(Long captureId, Long jobPostingId, ExtractionStatus targetStatus) {
        Optional<JobCaptureEntity> captureOpt = (captureId != null)
                ? jobCaptureRepository.findById(captureId)
                : jobCaptureRepository.findFirstByJobPostingIdOrderByCapturedAtDesc(jobPostingId);

        captureOpt.ifPresent(capture -> {
            if (!isTerminalStatus(capture.getCaptureStatus())) {
                capture.setCaptureStatus(targetStatus);
                jobCaptureRepository.save(capture);
            }
        });
    }

    private boolean isTerminalStatus(ExtractionStatus status) {
        return status == ExtractionStatus.COMPLETED || status == ExtractionStatus.FAILED;
    }

    private String formatErrorMessage(String errorCode, String errorMessage) {
        String message = Objects.toString(errorMessage, "Job extraction failed");
        if (isNotBlank(errorCode)) {
            return "[" + errorCode.trim() + "] " + message;
        }
        return message;
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}