package com.applyflow.billing_service.dtos.payments;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatePaymentOrderResponse {

    private Long orderId;
    private String razorpayOrderId;
    private long amountInSubunits;
    private String currency;
    private String keyId;
    private String packageName;
    private int creditsToGrant;
}