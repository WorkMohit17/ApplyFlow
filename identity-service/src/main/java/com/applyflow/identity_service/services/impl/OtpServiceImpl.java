package com.applyflow.identity_service.services.impl;

import com.applyflow.identity_service.entities.OTPVerificationEntity;
import com.applyflow.identity_service.enums.OTPPurpose;
import com.applyflow.identity_service.enums.OTPStatus;
import com.applyflow.identity_service.exceptions.BadRequestException;
import com.applyflow.identity_service.repositories.OTPVerificationRepository;
import com.applyflow.identity_service.services.EmailService;
import com.applyflow.identity_service.services.OtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class OtpServiceImpl implements OtpService {

    public static final int OTP_EXPIRATION_MINUTES = 5;
    public static final int RESEND_COOLDOWN_SECONDS = 60;
    public static final int MAX_INCORRECT_ATTEMPTS = 5;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OTPVerificationRepository otpVerificationRepository;
    private final EmailService emailService;

    @Value("${otp.secret.pepper}")
    private String otpPepper;

    @Override
    @Transactional
    public void generateAndSendOtp(String normalizedEmail, OTPPurpose purpose, String pendingFullName, String pendingPasswordHash) {
        LocalDateTime now = LocalDateTime.now();

        OTPVerificationEntity entity = otpVerificationRepository
                .findByEmailAndPurpose(normalizedEmail, purpose)
                .orElseGet(OTPVerificationEntity::new);

        if (entity.getId() != null
                && entity.getStatus() == OTPStatus.PENDING
                && entity.getLastSentAt() != null
                && entity.getLastSentAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            throw new BadRequestException("Please wait before requesting another OTP.");
        }

        String rawOtp = generateSixDigitOtp();

        entity.setEmail(normalizedEmail);
        entity.setPurpose(purpose);
        entity.setOtpHash(hmacHash(normalizedEmail, purpose, rawOtp));
        entity.setStatus(OTPStatus.PENDING);
        entity.setAttemptCount(0);
        entity.setExpiresAt(now.plusMinutes(OTP_EXPIRATION_MINUTES));
        entity.setLastSentAt(now);
        entity.setUsedAt(null);

        if (purpose == OTPPurpose.REGISTRATION) {
            entity.setPendingFullName(pendingFullName);
            entity.setPendingPasswordHash(pendingPasswordHash);
        } else {
            entity.setPendingFullName(null);
            entity.setPendingPasswordHash(null);
        }

        otpVerificationRepository.save(entity);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    emailService.sendOtpEmail(normalizedEmail, rawOtp, purpose);
                }
            });
        } else {
            emailService.sendOtpEmail(normalizedEmail, rawOtp, purpose);
        }
    }

    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public OTPVerificationEntity verifyAndConsumeOtp(String normalizedEmail, OTPPurpose purpose, String rawOtp) {
        OTPVerificationEntity entity = otpVerificationRepository
                .findByEmailAndPurpose(normalizedEmail, purpose)
                .orElseThrow(() -> new BadRequestException("No active OTP request found. Request a new OTP."));

        LocalDateTime now = LocalDateTime.now();

        if (entity.getUsedAt() != null || entity.getStatus() == OTPStatus.VERIFIED) {
            throw new BadRequestException("This OTP has already been used. Request a new OTP.");
        }

        if (entity.getExpiresAt().isBefore(now)) {
            entity.setStatus(OTPStatus.EXPIRED);
            otpVerificationRepository.save(entity);
            throw new BadRequestException("This OTP has already expired. Request a new OTP.");
        }

        if (entity.getAttemptCount() >= MAX_INCORRECT_ATTEMPTS) {
            entity.setStatus(OTPStatus.EXPIRED);
            otpVerificationRepository.save(entity);
            throw new BadRequestException("Maximum verification attempts exceeded. Request a new OTP.");
        }

        String expectedHash = entity.getOtpHash();
        String incomingHash = hmacHash(normalizedEmail, purpose, rawOtp.trim());

        boolean matches = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                incomingHash.getBytes(StandardCharsets.UTF_8)
        );

        if (!matches) {
            entity.setAttemptCount(entity.getAttemptCount() + 1);
            if (entity.getAttemptCount() >= MAX_INCORRECT_ATTEMPTS) {
                entity.setStatus(OTPStatus.EXPIRED);
            }
            otpVerificationRepository.save(entity);
            throw new BadRequestException("Invalid OTP. Please try again.");
        }

        entity.setStatus(OTPStatus.VERIFIED);
        entity.setUsedAt(now);
        return otpVerificationRepository.save(entity);
    }

    private String generateSixDigitOtp() {
        int code = 100_000 + SECURE_RANDOM.nextInt(900_000);
        return String.valueOf(code);
    }

    private String hmacHash(String email, OTPPurpose purpose, String rawOtp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(otpPepper.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            String payload = email + ":" + purpose.name() + ":" + rawOtp;
            byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Failed to compute OTP HMAC", e);
        }
    }
}