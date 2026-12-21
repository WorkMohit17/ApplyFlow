package com.applyflow.billing_service.entities;

import com.applyflow.billing_service.enums.PackageTier;
import com.applyflow.billing_service.enums.PaymentOrderStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "payment_orders",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_payment_orders_receipt_id", columnNames = "receipt_id"),
                @UniqueConstraint(name = "uk_payment_orders_razorpay_order_id", columnNames = "razorpay_order_id"),
                @UniqueConstraint(name = "uk_payment_orders_razorpay_payment_id", columnNames = "razorpay_payment_id")
        },
        indexes = {
                @Index(name = "idx_payment_orders_user_created_at", columnList = "user_id, created_at"),
                @Index(name = "idx_payment_orders_package_id", columnList = "package_id"),
                @Index(name = "idx_payment_orders_status", columnList = "status"),
                @Index(name = "idx_payment_orders_status_credits_issued", columnList = "status, credits_issued")
        }
)
public class PaymentOrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 64)
    @Column(name = "receipt_id", nullable = false, updatable = false, length = 64)
    private String receiptId;

    @Size(max = 100)
    @Column(name = "razorpay_order_id", length = 100)
    private String razorpayOrderId;

    @Size(max = 100)
    @Column(name = "razorpay_payment_id", length = 100)
    private String razorpayPaymentId;

    @Size(max = 255)
    @Column(name = "razorpay_signature", length = 255)
    private String razorpaySignature;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "package_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_payment_orders_package")
    )
    private RechargePackages rechargePackage;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "package_tier", nullable = false, updatable = false, length = 20)
    private PackageTier packageTier;

    @NotBlank
    @Size(max = 100)
    @Column(name = "package_name", nullable = false, updatable = false, length = 100)
    private String packageName;

    @Min(1)
    @Column(name = "credits_to_grant", nullable = false, updatable = false)
    private int creditsToGrant;

    @Column(name = "credits_issued", nullable = false)
    private boolean creditsIssued = false;

    @NotNull
    @DecimalMin(value = "0.01")
    @Column(name = "amount", nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @NotBlank
    @Size(min = 3, max = 3)
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency = "INR";

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentOrderStatus status = PaymentOrderStatus.INITIATED;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "captured_at")
    private LocalDateTime capturedAt;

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
}