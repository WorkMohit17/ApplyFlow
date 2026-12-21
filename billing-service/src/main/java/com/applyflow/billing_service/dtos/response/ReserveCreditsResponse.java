package com.applyflow.billing_service.dtos.response;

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
public class ReserveCreditsResponse {

    private String quotaReservationKey;
    private boolean reserved;
    private long freeHeld;
    private long purchasedHeld;
    private long availableCreditsAfter;
    private long reservedCreditsAfter;
}