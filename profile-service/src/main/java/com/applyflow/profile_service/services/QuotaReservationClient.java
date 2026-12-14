package com.applyflow.profile_service.services;

public interface QuotaReservationClient {

    void reserveExtractionCredit(Long userId, Long resumeId, String quotaReservationKey);
    void releaseExtractionCredit(Long userId, Long resumeId, String quotaReservationKey);
}