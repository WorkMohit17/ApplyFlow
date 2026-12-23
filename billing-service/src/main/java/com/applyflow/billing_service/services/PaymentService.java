package com.applyflow.billing_service.services;

import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderRequest;
import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.PaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.VerifyPaymentRequest;
import com.applyflow.billing_service.dtos.response.PageResponse;
import org.springframework.data.domain.Pageable;

public interface PaymentService {

    CreatePaymentOrderResponse createPaymentOrder(Long userId, CreatePaymentOrderRequest request);
    PaymentOrderResponse verifyPayment(Long userId, VerifyPaymentRequest request);
    PaymentOrderResponse syncPaymentOrder(Long userId, Long orderId);
    PaymentOrderResponse cancelPaymentOrder(Long userId, Long orderId);
    void handleRazorpayWebhook(String rawPayload, String signatureHeader, String eventId);
    PaymentOrderResponse getPaymentOrder(Long userId, Long orderId);
    PageResponse<PaymentOrderResponse> getPaymentHistory(Long userId, Pageable pageable);
    int reconcilePendingOrders();
}