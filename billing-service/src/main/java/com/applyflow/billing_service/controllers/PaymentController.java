package com.applyflow.billing_service.controllers;

import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderRequest;
import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.PaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.VerifyPaymentRequest;
import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.services.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/billing/payments")
@RequiredArgsConstructor
public class PaymentController {

    private static final String USER_ID_HEADER = "X-User-Id";

    private final PaymentService paymentService;

    @PostMapping("/orders")
    public ResponseEntity<CreatePaymentOrderResponse> createPaymentOrder(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @Valid @RequestBody CreatePaymentOrderRequest request
    ) {
        CreatePaymentOrderResponse response = paymentService.createPaymentOrder(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentOrderResponse> verifyPayment(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @Valid @RequestBody VerifyPaymentRequest request
    ) {
        return ResponseEntity.ok(paymentService.verifyPayment(userId, request));
    }

    @GetMapping("/orders")
    public ResponseEntity<PageResponse<PaymentOrderResponse>> getPaymentOrders(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1")
            @Max(value = 100, message = "Page size must not exceed 100") int size
    ) {
        return ResponseEntity.ok(paymentService.getPaymentHistory(userId, PageRequest.of(page, size)));
    }

    @GetMapping("/orders/{orderId}")
    public ResponseEntity<PaymentOrderResponse> getPaymentOrder(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @PathVariable @Positive(message = "orderId must be positive") Long orderId
    ) {
        return ResponseEntity.ok(paymentService.getPaymentOrder(userId, orderId));
    }

    @PostMapping("/orders/{orderId}/sync")
    public ResponseEntity<PaymentOrderResponse> syncPaymentOrder(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @PathVariable @Positive(message = "orderId must be positive") Long orderId
    ) {
        return ResponseEntity.ok(paymentService.syncPaymentOrder(userId, orderId));
    }

    @PostMapping("/orders/{orderId}/cancel")
    public ResponseEntity<PaymentOrderResponse> cancelPaymentOrder(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @PathVariable @Positive(message = "orderId must be positive") Long orderId
    ) {
        return ResponseEntity.ok(paymentService.cancelPaymentOrder(userId, orderId));
    }
}