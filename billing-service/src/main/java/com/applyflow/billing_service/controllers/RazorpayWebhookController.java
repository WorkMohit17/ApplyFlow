package com.applyflow.billing_service.controllers;

import com.applyflow.billing_service.services.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing/webhooks/razorpay")
@RequiredArgsConstructor
public class RazorpayWebhookController {

    private static final String SIGNATURE_HEADER = "X-Razorpay-Signature";
    private static final String EVENT_ID_HEADER = "X-Razorpay-Event-Id";

    private final PaymentService paymentService;

    @PostMapping
    public ResponseEntity<Void> handleRazorpayWebhook(
            @RequestBody String rawBody,
            @RequestHeader(SIGNATURE_HEADER) String signature,
            @RequestHeader(value = EVENT_ID_HEADER, required = false) String eventId
    ) {
        paymentService.handleRazorpayWebhook(rawBody, signature, eventId);
        return ResponseEntity.ok().build();
    }
}