package com.applyflow.identity_service.services.impl;

import com.applyflow.identity_service.entities.OTPVerificationEntity;
import com.applyflow.identity_service.enums.OTPPurpose;
import com.applyflow.identity_service.enums.OTPStatus;
import com.applyflow.identity_service.exceptions.BadRequestException;
import com.applyflow.identity_service.repositories.OTPVerificationRepository;
import com.applyflow.identity_service.services.OtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    public static final int MAX_REQUESTS_PER_HOUR = 5;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OTPVerificationRepository otpVerificationRepository;

    private final SmtpEmailServiceImpl emailService;

    @Value("${otp.secret.pepper}")
    private String otpPepper;

    @Override
    @Transactional
    public void generateAndSendOtp(String normalizedEmail, OTPPurpose purpose, String pendingFullName, String pendingPasswordHash) {
        LocalDateTime now = LocalDateTime.now();
        OTPVerificationEntity entity = otpVerificationRepository
                .findByEmailAndPurpose(normalizedEmail, purpose)
                .orElseGet(OTPVerificationEntity::new);

        entity.setEmail(normalizedEmail);
        entity.setPurpose(purpose);
        entity.setOtpHash(pendingPasswordHash);
        entity.setStatus(OTPStatus.PENDING);
        entity.setExpiresAt(now.plusMinutes(OTP_EXPIRATION_MINUTES));
        entity.setLastSentAt(now);
        entity.setUsedAt(null);

        String rawOtp = generateSixDigitOtp();
        entity.setOtpHash(hmacHash(normalizedEmail, purpose, rawOtp));

        if (purpose == OTPPurpose.REGISTRATION) {
            entity.setPendingFullName(pendingFullName);
            entity.setPendingPasswordHash(pendingPasswordHash);
        }

        otpVerificationRepository.save(entity);
        emailService.sendOtpEmail(normalizedEmail, rawOtp, purpose);
    }

    @Override
    @Transactional
    public OTPVerificationEntity verifyAndConsumeOtp(String normalizedEmail, OTPPurpose purpose, String rawOtp) {
        OTPVerificationEntity entity = otpVerificationRepository
                .findByEmailAndPurpose(normalizedEmail, purpose)
                .orElseThrow(() -> new BadRequestException("No active OTP request found. Request a new OTP."));

        LocalDateTime now = LocalDateTime.now();

        if(entity.getUsedAt() != null){
            throw new BadRequestException("This OTP has already been used. Request a new OTP.");
        }

        if(entity.getExpiresAt().isBefore(now)){
            throw new BadRequestException("This OTP has already expired. Request a new OTP.");
        }

        String expectedHash = entity.getOtpHash();
        String incomingHash = hmacHash(normalizedEmail, purpose, rawOtp.trim());

        boolean matches = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                incomingHash.getBytes(StandardCharsets.UTF_8)
        );

        if(!matches){
            throw new BadRequestException("Invalid OTP hash. Request a new OTP.");
        }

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
