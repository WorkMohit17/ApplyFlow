package com.applyflow.identity_service.services.impl;

import com.applyflow.identity_service.enums.OTPPurpose;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class SmtpEmailServiceImpl implements com.applyflow.identity_service.services.EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Override
    @Async
    public void sendOtpEmail(String toEmail, String otp, OTPPurpose purpose) {
        String subject = purpose == OTPPurpose.REGISTRATION
                ? "ApplyFlow verification code: " + otp
                : "ApplyFlow password reset code: " + otp;

        String actionText = purpose == OTPPurpose.REGISTRATION
                ? "complete your ApplyFlow registration"
                : "reset your ApplyFlow password";

        String plainText = """
                Use the verification code below to %s:

                %s

                This code expires in 5 minutes and allows up to 5 attempts.
                If you did not request this code, you can safely ignore this email.
                """.formatted(actionText, otp);

        String htmlText = """
                <div style="font-family: Arial, sans-serif; max-width: 480px; margin: 0 auto; color: #111827;">
                  <h2 style="font-size: 18px; margin-bottom: 12px;">ApplyFlow Verification</h2>
                  <p style="font-size: 14px; line-height: 1.5;">Use the verification code below to %s:</p>
                  <div style="font-size: 28px; font-weight: 700; letter-spacing: 6px; padding: 14px 18px; background: #f3f4f6; border-radius: 6px; text-align: center; margin: 16px 0;">
                    %s
                  </div>
                  <p style="font-size: 12px; color: #4b5563;">This code expires in 5 minutes and allows up to 5 attempts. If you did not request this, ignore this email.</p>
                </div>
                """.formatted(actionText, otp);

        if (fromEmail == null || fromEmail.isBlank()) {
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name()
            );
            helper.setFrom(new InternetAddress(fromEmail, "ApplyFlow"));
            helper.setReplyTo(fromEmail);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(plainText, htmlText);

            mailSender.send(mimeMessage);
        } catch (Exception ex) {
            log.error("Failed to dispatch OTP email to {}: {}", toEmail, ex.getMessage());
        }
    }
}
