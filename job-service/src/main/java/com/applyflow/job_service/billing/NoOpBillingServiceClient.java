package com.applyflow.job_service.billing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(name = "billing-service-enabled", havingValue = "false", matchIfMissing = true)
public class NoOpBillingServiceClient implements BillingServiceClient {

    @Override
    public QuotaReservationResult consumeOrReserveQuota(
            Long userId,
            String featureType,
            String quotaReservationKey,
            String resourceReference,
            boolean allowPaidCredits
    ) {
        log.info("Billing service disabled; auto-approving quota [userId={}, featureType={}, reservationKey={}]",
                userId, featureType, quotaReservationKey);
        return new QuotaReservationResult(
                true,
                quotaReservationKey,
                "Billing service disabled; quota auto-approved"
        );
    }

    @Override
    public void captureQuotaSilently(Long userId, String quotaReservationKey, Long referenceId) {
        log.info("Billing service disabled; skipping quota capture [userId={}, reservationKey={}, referenceId={}]",
                userId, quotaReservationKey, referenceId);
    }

    @Override
    public void releaseOrRefundQuotaSilently(Long userId, String quotaReservationKey) {
        log.info("Billing service disabled; skipping quota release [userId={}, reservationKey={}]",
                userId, quotaReservationKey);
    }
}