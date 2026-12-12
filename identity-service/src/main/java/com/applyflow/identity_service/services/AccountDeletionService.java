package com.applyflow.identity_service.services;

import com.applyflow.identity_service.dtos.AccountDeletionResponse;

public interface AccountDeletionService {
    AccountDeletionResponse deleteAccount(Long userId);
}
