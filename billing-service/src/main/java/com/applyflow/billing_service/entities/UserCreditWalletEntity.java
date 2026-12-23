package com.applyflow.billing_service.entities;

import com.applyflow.billing_service.enums.WalletStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "user_credit_wallets",
        indexes = {
                @Index(name = "idx_user_credit_wallets_status", columnList = "status"),
                @Index(name = "idx_user_credit_wallets_last_free_grant_period", columnList = "last_free_grant_period")
        }
)
public class UserCreditWalletEntity {

    @Id
    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Min(0)
    @Column(name = "monthly_free_credits", nullable = false)
    private long monthlyFreeCredits = 0L;

    @Min(0)
    @Column(name = "purchased_credits", nullable = false)
    private long purchasedCredits = 0L;

    @Min(0)
    @Column(name = "reserved_credits", nullable = false)
    private long reservedCredits = 0L;

    @Min(0)
    @Column(name = "total_credits", nullable = false)
    private long totalCredits = 0L;

    @Min(0)
    @Column(name = "total_debits", nullable = false)
    private long totalDebits = 0L;

    @NotBlank
    @Size(min = 3, max = 3)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private WalletStatus status = WalletStatus.ACTIVE;

    @Column(name = "last_free_grant_period")
    private LocalDate lastFreeGrantPeriod;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @OneToMany(mappedBy = "wallet", fetch = FetchType.LAZY)
    private List<MonthlyFreeCreditGrantEntity> monthlyFreeCreditGrants = new ArrayList<>();

    @OneToMany(mappedBy = "wallet", fetch = FetchType.LAZY)
    private List<WalletLedgerEntries> ledgerEntries = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void addMonthlyFreeCreditGrant(MonthlyFreeCreditGrantEntity grant) {
        monthlyFreeCreditGrants.add(grant);
        grant.setWallet(this);
    }

    public void addLedgerEntry(WalletLedgerEntries entry) {
        ledgerEntries.add(entry);
        entry.setWallet(this);
    }

    public long getAvailableCredits() {
        return Math.max(0L, (this.monthlyFreeCredits + this.purchasedCredits) - this.reservedCredits);
    }
}