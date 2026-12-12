package com.applyflow.identity_service.entities;

import com.applyflow.identity_service.enums.OTPPurpose;
import com.applyflow.identity_service.enums.OTPStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "otp_verifications",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_otp_email_purpose", columnNames = {"email", "purpose"})
        },
        indexes = {
                @Index(name = "idx_otp_email_purpose_status", columnList = "email, purpose, status"),
                @Index(name = "idx_otp_expires_at", columnList = "expires_at")
        }
)
public class OTPVerificationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Email
    @Size(max = 255)
    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30)
    private OTPPurpose purpose;

    @Column(name = "pending_full_name", length = 100)
    private String pendingFullName;

    @Column(name = "pending_password_hash", length = 255)
    private String pendingPasswordHash;

    @NotBlank
    @Column(name = "otp_hash", nullable = false, length = 255)
    private String otpHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OTPStatus status = OTPStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @NotNull
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "last_sent_at")
    private LocalDateTime lastSentAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (lastSentAt == null) {
            lastSentAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}