package com.applyflow.billing_service.services;

import com.applyflow.billing_service.dtos.events.envelopes.UserDeletedEnvelope;
import com.applyflow.billing_service.dtos.events.envelopes.UserRegisteredEnvelope;
import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.dtos.response.WalletBalanceResponse;
import com.applyflow.billing_service.dtos.response.WalletTransactionResponse;
import org.springframework.data.domain.Pageable;

public interface WalletService {

    WalletBalanceResponse getWalletBalance(Long userId);
    PageResponse<WalletTransactionResponse> getTransactions(Long userId, Pageable pageable);
    void provisionWalletForRegisteredUser(UserRegisteredEnvelope envelope, String topic);
    void closeWalletForDeletedUser(UserDeletedEnvelope envelope, String topic);
    void grantCurrentMonthFreeCredits(Long userId);
    int expireOverdueMonthlyGrants();
}