package com.applyflow.billing_service.scheduler;

import com.applyflow.billing_service.services.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "billing.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReconciliationScheduler {

    private final PaymentService paymentService;

    @Scheduled(
            fixedDelayString = "${billing.scheduling.payment-reconciliation-fixed-delay-ms:300000}",
            initialDelayString = "${billing.scheduling.payment-reconciliation-initial-delay-ms:120000}"
    )
    public void reconcilePendingPayments() {
        long startMs = System.currentTimeMillis();
        try {
            int updatedCount = paymentService.reconcilePendingOrders();
            long elapsedMs = System.currentTimeMillis() - startMs;
            if (updatedCount > 0) {
                log.info("Reconciled {} payment order(s) in {} ms", updatedCount, elapsedMs);
            } else {
                log.debug("No pending payment orders required reconciliation ({} ms)", elapsedMs);
            }
        } catch (Exception ex) {
            log.error("Payment reconciliation job failed: {}", ex.getMessage(), ex);
        }
    }
}