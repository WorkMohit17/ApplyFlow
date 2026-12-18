package com.applyflow.job_service.billing;

public interface BillingServiceClient {

    record QuotaReservationResult(
            boolean allowed,
            String quotaReservationKey,
            String message
    ) {
    }

    QuotaReservationResult consumeOrReserveQuota(
            Long userId,
            String featureType,
            String quotaReservationKey,
            String resourceReference,
            boolean allowPaidCredits
    );

    void releaseOrRefundQuotaSilently(Long userId, String quotaReservationKey);
}