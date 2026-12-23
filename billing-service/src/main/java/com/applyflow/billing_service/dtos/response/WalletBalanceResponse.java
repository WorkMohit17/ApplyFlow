package com.applyflow.billing_service.dtos.response;

import com.applyflow.billing_service.enums.WalletStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletBalanceResponse {

    private long monthlyFreeCredits;
    private long purchasedCredits;
    private long totalAvailableCredits;
    private long reservedCredits;
    private WalletStatus status;
    private LocalDate lastFreeGrantPeriod;
}