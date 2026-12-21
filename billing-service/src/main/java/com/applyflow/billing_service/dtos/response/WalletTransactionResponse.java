package com.applyflow.billing_service.dtos.response;

import com.applyflow.billing_service.enums.AiFeatureType;
import com.applyflow.billing_service.enums.BillingReferenceType;
import com.applyflow.billing_service.enums.CreditBucket;
import com.applyflow.billing_service.enums.WalletEntryType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletTransactionResponse {

    private Long id;
    private WalletEntryType entryType;
    private CreditBucket creditBucket;
    private AiFeatureType featureType;
    private long amount;
    private long freeBalanceAfter;
    private long purchasedBalanceAfter;
    private long reservedBalanceAfter;
    private BillingReferenceType referenceType;
    private Long referenceId;
    private String description;
    private LocalDateTime createdAt;
}