package com.applyflow.billing_service.scheduler;

import com.applyflow.billing_service.services.CreditReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "billing.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class StaleReservationSweeperScheduler {

    private final CreditReservationService creditReservationService;

    @Scheduled(
            fixedDelayString = "${billing.scheduling.stale-reservation-fixed-delay-ms}",
            initialDelayString = "${billing.scheduling.stale-reservation-initial-delay-ms}"
    )
    public void sweepStaleReservations() {
        long startMs = System.currentTimeMillis();
        try {
            int releasedCount = creditReservationService.releaseExpiredReservations();
            long elapsedMs = System.currentTimeMillis() - startMs;

            if (releasedCount > 0) {
                log.info("Released {} stale credit reservation(s) in {} ms", releasedCount, elapsedMs);
            } else {
                log.debug("No stale credit reservations found ({} ms)", elapsedMs);
            }
        } catch (Exception ex) {
            log.error("Stale reservation sweeper failed: {}", ex.getMessage(), ex);
        }
    }
}