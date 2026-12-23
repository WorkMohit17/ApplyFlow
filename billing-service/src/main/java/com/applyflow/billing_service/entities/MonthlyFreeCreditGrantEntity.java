package com.applyflow.billing_service.entities;

import com.applyflow.billing_service.enums.GrantStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "monthly_free_credit_grants",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_monthly_grants_user_period",
                        columnNames = {"user_id", "billing_period"}
                )
        },
        indexes = {
                @Index(name = "idx_monthly_grants_user_id", columnList = "user_id"),
                @Index(name = "idx_monthly_grants_status_expires_at", columnList = "status, expires_at")
        }
)
public class MonthlyFreeCreditGrantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_monthly_free_credit_grants_wallet")
    )
    private UserCreditWalletEntity wallet;

    @NotNull
    @Column(name = "billing_period", nullable = false, updatable = false)
    private LocalDate billingPeriod;

    @Min(0)
    @Column(name = "credits_granted", nullable = false, updatable = false)
    private int creditsGranted;

    @Min(0)
    @Column(name = "credits_used", nullable = false)
    private int creditsUsed = 0;

    @Min(0)
    @Column(name = "credits_expired", nullable = false)
    private int creditsExpired = 0;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private GrantStatus status = GrantStatus.ACTIVE;

    @NotNull
    @Column(name = "granted_at", nullable = false, updatable = false)
    private LocalDateTime grantedAt;

    @NotNull
    @Column(name = "expires_at", nullable = false, updatable = false)
    private LocalDateTime expiresAt;

    @PrePersist
    protected void onCreate() {
        if (this.grantedAt == null) {
            this.grantedAt = LocalDateTime.now();
        }
    }

    public int getRemainingCredits() {
        return Math.max(0, this.creditsGranted - this.creditsUsed - this.creditsExpired);
    }
}