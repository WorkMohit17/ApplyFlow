package com.applyflow.billing_service.services;

import com.applyflow.billing_service.dtos.request.ReserveCreditsRequest;
import com.applyflow.billing_service.dtos.response.ReserveCreditsResponse;

public interface CreditReservationService {

    ReserveCreditsResponse reserveCredits(ReserveCreditsRequest request);
    void captureReservation(Long userId, String quotaReservationKey, Long referenceId);
    void releaseReservation(Long userId, String quotaReservationKey, String reason);
    int releaseExpiredReservations();
}