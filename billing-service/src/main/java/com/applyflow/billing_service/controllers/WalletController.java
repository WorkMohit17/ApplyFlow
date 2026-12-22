package com.applyflow.billing_service.controllers;

import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.dtos.response.WalletBalanceResponse;
import com.applyflow.billing_service.dtos.response.WalletTransactionResponse;
import com.applyflow.billing_service.services.WalletService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/billing/wallet")
@RequiredArgsConstructor
public class WalletController {

    private static final String USER_ID_HEADER = "X-User-Id";

    private final WalletService walletService;

    @GetMapping("/balance")
    public ResponseEntity<WalletBalanceResponse> getBalance(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId
    ) {
        return ResponseEntity.ok(walletService.getWalletBalance(userId));
    }

    @GetMapping("/transactions")
    public ResponseEntity<PageResponse<WalletTransactionResponse>> getTransactions(
            @RequestHeader(USER_ID_HEADER) @Positive(message = "X-User-Id must be positive") Long userId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1")
            @Max(value = 100, message = "Page size must not exceed 100") int size
    ) {
        return ResponseEntity.ok(walletService.getTransactions(userId, PageRequest.of(page, size)));
    }
}