package com.applyflow.billing_service.dtos.payments;

import com.applyflow.billing_service.enums.PackageTier;
import com.applyflow.billing_service.enums.PaymentOrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentOrderResponse {

    private Long id;
    private String receiptId;
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private Long packageId;
    private PackageTier packageTier;
    private String packageName;
    private int creditsToGrant;
    private boolean creditsIssued;
    private BigDecimal amount;
    private String currency;
    private PaymentOrderStatus status;
    private String failureReason;
    private LocalDateTime capturedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}