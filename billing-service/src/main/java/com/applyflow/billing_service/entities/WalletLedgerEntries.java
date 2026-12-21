package com.applyflow.billing_service.entities;

import com.applyflow.billing_service.enums.AiFeatureType;
import com.applyflow.billing_service.enums.BillingReferenceType;
import com.applyflow.billing_service.enums.CreditBucket;
import com.applyflow.billing_service.enums.WalletEntryType;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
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
        name = "wallet_ledger_entries",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_wallet_ledger_idempotency_key", columnNames = "idempotency_key")
        },
        indexes = {
                @Index(name = "idx_wallet_ledger_user_created_at", columnList = "user_id, created_at"),
                @Index(name = "idx_wallet_ledger_user_entry_type", columnList = "user_id, entry_type"),
                @Index(name = "idx_wallet_ledger_reference", columnList = "reference_type, reference_id"),
                @Index(name = "idx_wallet_ledger_reserved_entry_id", columnList = "reserved_entry_id")
        }
)
public class WalletLedgerEntries {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 120)
    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 120)
    private String idempotencyKey;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_wallet_ledger_entries_wallet")
    )
    private UserCreditWalletEntity wallet;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, updatable = false, length = 30)
    private WalletEntryType entryType;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "credit_bucket", nullable = false, updatable = false, length = 20)
    private CreditBucket creditBucket;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "feature_type", nullable = false, updatable = false, length = 30)
    private AiFeatureType featureType = AiFeatureType.NONE;

    // Signed delta: positive for credits/releases/refunds, negative for debits/expiries/reserves (or follow one convention consistently).
    @Column(name = "amount", nullable = false, updatable = false)
    private long amount;

    @Min(0)
    @Column(name = "free_balance_after", nullable = false, updatable = false)
    private long freeBalanceAfter;

    @Min(0)
    @Column(name = "purchased_balance_after", nullable = false, updatable = false)
    private long purchasedBalanceAfter;

    @Min(0)
    @Column(name = "reserved_balance_after", nullable = false, updatable = false)
    private long reservedBalanceAfter;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type", nullable = false, updatable = false, length = 30)
    private BillingReferenceType referenceType;

    @Column(name = "reference_id", updatable = false)
    private Long referenceId;

    @Column(name = "reserved_entry_id", updatable = false)
    private Long reservedEntryId;

    @Column(name = "description", updatable = false, columnDefinition = "TEXT")
    private String description;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}