package com.applyflow.identity_service.services;

import com.applyflow.identity_service.enums.OTPPurpose;

public interface EmailService {
    void sendOtpEmail(String toEmail, String otp, OTPPurpose purpose);
}
