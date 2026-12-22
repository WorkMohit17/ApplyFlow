package com.applyflow.billing_service.mappers;

import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.PaymentOrderResponse;
import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.dtos.response.RechargePackageResponse;
import com.applyflow.billing_service.entities.PaymentOrderEntity;
import com.applyflow.billing_service.entities.RechargePackages;
import com.applyflow.billing_service.enums.PaymentOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PaymentMapper {

    public RechargePackageResponse toPackageResponse(RechargePackages pkg) {
        return RechargePackageResponse.fromEntity(pkg);
    }

    public List<RechargePackageResponse> toPackageResponseList(List<RechargePackages> packages) {
        if (packages == null || packages.isEmpty()) {
            return List.of();
        }
        return packages.stream()
                .map(this::toPackageResponse)
                .toList();
    }

    public PaymentOrderEntity toInitiatedOrderEntity(
            Long userId,
            RechargePackages pkg,
            String receiptId
    ) {
        PaymentOrderEntity order = new PaymentOrderEntity();
        order.setReceiptId(receiptId);
        order.setUserId(userId);
        order.setRechargePackage(pkg);
        order.setPackageTier(pkg.getTier());
        order.setPackageName(pkg.getName());
        order.setCreditsToGrant(pkg.getTotalCredits());
        order.setCreditsIssued(false);
        order.setAmount(pkg.getPrice());
        order.setCurrency(pkg.getCurrency());
        order.setStatus(PaymentOrderStatus.INITIATED);
        return order;
    }

    public CreatePaymentOrderResponse toCreatePaymentOrderResponse(
            PaymentOrderEntity order,
            long amountInSubunits,
            String keyId
    ) {
        if (order == null) {
            return null;
        }
        return CreatePaymentOrderResponse.builder()
                .orderId(order.getId())
                .razorpayOrderId(order.getRazorpayOrderId())
                .amountInSubunits(amountInSubunits)
                .currency(order.getCurrency())
                .keyId(keyId)
                .packageName(order.getPackageName())
                .creditsToGrant(order.getCreditsToGrant())
                .build();
    }

    public PaymentOrderResponse toPaymentOrderResponse(PaymentOrderEntity order) {
        if (order == null) {
            return null;
        }
        return PaymentOrderResponse.builder()
                .id(order.getId())
                .receiptId(order.getReceiptId())
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(order.getRazorpayPaymentId())
                .packageId(order.getRechargePackage() != null ? order.getRechargePackage().getId() : null)
                .packageTier(order.getPackageTier())
                .packageName(order.getPackageName())
                .creditsToGrant(order.getCreditsToGrant())
                .creditsIssued(order.isCreditsIssued())
                .amount(order.getAmount())
                .currency(order.getCurrency())
                .status(order.getStatus())
                .failureReason(order.getFailureReason())
                .capturedAt(order.getCapturedAt())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }

    public PageResponse<PaymentOrderResponse> toPagedPaymentOrderResponse(Page<PaymentOrderEntity> page) {
        if (page == null) {
            return PageResponse.of(List.of(), 0, 0, 0L, 0);
        }
        List<PaymentOrderResponse> content = page.getContent()
                .stream()
                .map(this::toPaymentOrderResponse)
                .toList();

        return PageResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}