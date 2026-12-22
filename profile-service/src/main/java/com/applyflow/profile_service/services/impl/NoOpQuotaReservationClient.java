package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.services.QuotaReservationClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@ConditionalOnProperty(name = "billing.service.enabled", havingValue = "false", matchIfMissing = true)
public class NoOpQuotaReservationClient implements QuotaReservationClient {

    @Override
    public void reserveExtractionCredit(Long userId, Long resumeId, String quotaReservationKey) {
        log.info("Billing service disabled; auto-approving quota reservation [userId={}, resumeId={}, key={}]",
                userId, resumeId, quotaReservationKey);
    }

    @Override
    public void captureExtractionCreditSilently(Long userId, Long resumeId, String quotaReservationKey) {
        log.info("Billing service disabled; skipping quota capture [userId={}, resumeId={}, key={}]",
                userId, resumeId, quotaReservationKey);
    }

    @Override
    public void releaseExtractionCreditSilently(Long userId, Long resumeId, String quotaReservationKey) {
        log.info("Billing service disabled; skipping quota release [userId={}, resumeId={}, key={}]",
                userId, resumeId, quotaReservationKey);
    }
}