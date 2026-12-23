package com.applyflow.profile_service.services;

public interface QuotaReservationClient {

    void reserveExtractionCredit(Long userId, Long resumeId, String quotaReservationKey);
    void captureExtractionCreditSilently(Long userId, Long resumeId, String quotaReservationKey);
    void releaseExtractionCreditSilently(Long userId, Long resumeId, String quotaReservationKey);
}