package com.applyflow.identity_service.services;

import com.applyflow.identity_service.entities.OTPVerificationEntity;
import com.applyflow.identity_service.enums.OTPPurpose;

public interface OtpService {
    void generateAndSendOtp(
            String normalizedEmail,
            OTPPurpose purpose,
            String pendingFullName,
            String pendingPasswordHash
    );

    OTPVerificationEntity verifyAndConsumeOtp(String normalizedEmail, OTPPurpose purpose, String rawOtp);
}
