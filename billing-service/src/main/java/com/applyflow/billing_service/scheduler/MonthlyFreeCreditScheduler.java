package com.applyflow.billing_service.scheduler;

import com.applyflow.billing_service.config.BillingProperties;
import com.applyflow.billing_service.enums.WalletStatus;
import com.applyflow.billing_service.exceptions.WalletClosedException;
import com.applyflow.billing_service.exceptions.WalletNotFoundException;
import com.applyflow.billing_service.repositories.UserCreditWalletRepository;
import com.applyflow.billing_service.services.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "billing.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class MonthlyFreeCreditScheduler {

    private final WalletService walletService;
    private final UserCreditWalletRepository walletRepository;
    private final BillingProperties billingProperties;

    @Value("${billing.scheduling.monthly-grant-batch-size}")
    private int batchSize;

    @Scheduled(
            cron = "${billing.scheduling.monthly-rollover-cron}",
            zone = "UTC"
    )
    public void runMonthlyRollover() {
        LocalDate currentBillingPeriod = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1);
        long startMs = System.currentTimeMillis();

        int expiredGrants = 0;
        try {
            expiredGrants = walletService.expireOverdueMonthlyGrants();
        } catch (Exception ex) {
            log.error("Failed while expiring overdue monthly grants for period={}: {}",
                    currentBillingPeriod, ex.getMessage(), ex);
        }

        if (billingProperties.getMonthlyFreeCredits() <= 0) {
            log.info("Monthly rollover finished period={} expiredGrants={} (monthlyFreeCredits=0, grant skipped)",
                    currentBillingPeriod, expiredGrants);
            return;
        }

        int effectiveBatchSize = Math.max(1, batchSize);
        long lastUserId = 0L;
        int processed = 0;
        int skipped = 0;
        int failed = 0;

        while (true) {
            List<Long> userIds = walletRepository.findEligibleUserIdsForMonthlyGrant(
                    WalletStatus.ACTIVE,
                    currentBillingPeriod,
                    lastUserId,
                    PageRequest.of(0, effectiveBatchSize)
            );

            if (userIds.isEmpty()) {
                break;
            }

            for (Long userId : userIds) {
                try {
                    walletService.grantCurrentMonthFreeCredits(userId);
                    processed++;
                } catch (WalletClosedException | WalletNotFoundException ex) {
                    // Wallet closed or removed between batch lookup and row lock
                    skipped++;
                    log.debug("Skipped monthly grant userId={} period={}: {}",
                            userId, currentBillingPeriod, ex.getMessage());
                } catch (Exception ex) {
                    failed++;
                    log.error("Failed monthly grant userId={} period={}: {}",
                            userId, currentBillingPeriod, ex.getMessage(), ex);
                }
            }

            lastUserId = userIds.getLast();
            if (userIds.size() < effectiveBatchSize) {
                break;
            }
        }

        long elapsedMs = System.currentTimeMillis() - startMs;
        if (expiredGrants > 0 || processed > 0 || failed > 0) {
            log.info("Monthly rollover completed period={} expiredGrants={} processed={} skipped={} failed={} elapsedMs={}",
                    currentBillingPeriod, expiredGrants, processed, skipped, failed, elapsedMs);
        } else {
            log.debug("Monthly rollover no-op period={} elapsedMs={}", currentBillingPeriod, elapsedMs);
        }
    }
}