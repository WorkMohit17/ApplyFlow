package com.applyflow.billing_service.services.impl;

import com.applyflow.billing_service.config.BillingProperties;
import com.applyflow.billing_service.dtos.request.ReserveCreditsRequest;
import com.applyflow.billing_service.dtos.response.ReserveCreditsResponse;
import com.applyflow.billing_service.entities.MonthlyFreeCreditGrantEntity;
import com.applyflow.billing_service.entities.UserCreditWalletEntity;
import com.applyflow.billing_service.entities.WalletLedgerEntries;
import com.applyflow.billing_service.enums.AiFeatureType;
import com.applyflow.billing_service.enums.BillingReferenceType;
import com.applyflow.billing_service.enums.CreditBucket;
import com.applyflow.billing_service.enums.GrantStatus;
import com.applyflow.billing_service.enums.WalletEntryType;
import com.applyflow.billing_service.enums.WalletStatus;
import com.applyflow.billing_service.exceptions.InsufficientCreditsException;
import com.applyflow.billing_service.exceptions.ReservationNotFoundException;
import com.applyflow.billing_service.exceptions.WalletClosedException;
import com.applyflow.billing_service.exceptions.WalletNotFoundException;
import com.applyflow.billing_service.repositories.MonthlyFreeCreditGrantRepository;
import com.applyflow.billing_service.repositories.UserCreditWalletRepository;
import com.applyflow.billing_service.repositories.WalletLedgerEntriesRepository;
import com.applyflow.billing_service.services.CreditReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditReservationServiceImpl implements CreditReservationService {

    private static final String RESERVE_PREFIX = "reserve:";
    private static final String CAPTURE_PREFIX = "capture:";
    private static final String RELEASE_PREFIX = "release:";
    private static final String FREE_SUFFIX = ":FREE";
    private static final String PURCHASED_SUFFIX = ":PURCHASED";
    // Leaves headroom for "capture:" / "release:" + ":PURCHASED" within idempotency_key VARCHAR(120)
    private static final int MAX_RESERVATION_KEY_LENGTH = 100;

    private final UserCreditWalletRepository walletRepository;
    private final MonthlyFreeCreditGrantRepository grantRepository;
    private final WalletLedgerEntriesRepository ledgerRepository;
    private final BillingProperties billingProperties;
    private final TransactionTemplate transactionTemplate;

    private record ReservationRef(Long userId, String reservationKey) {
    }

    @Override
    @Transactional
    public ReserveCreditsResponse reserveCredits(ReserveCreditsRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("ReserveCreditsRequest must not be null");
        }
        validateUserId(request.getUserId());
        if (request.getFeatureType() == null) {
            throw new IllegalArgumentException("AiFeatureType is required");
        }
        String key = normalizeReservationKey(request.getQuotaReservationKey());

        UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(request.getUserId())
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + request.getUserId()));

        if (wallet.getStatus() != WalletStatus.ACTIVE) {
            throw new WalletClosedException("Wallet is " + wallet.getStatus() + " for userId=" + request.getUserId());
        }

        // Idempotent replay check before calculating balances
        String freeReserveKey = buildKey(RESERVE_PREFIX, key, FREE_SUFFIX);
        String purchasedReserveKey = buildKey(RESERVE_PREFIX, key, PURCHASED_SUFFIX);
        List<WalletLedgerEntries> existingReserves = ledgerRepository
                .findByIdempotencyKeyIn(List.of(freeReserveKey, purchasedReserveKey));

        if (!existingReserves.isEmpty()) {
            verifyReservationOwnership(existingReserves, request.getUserId(), key);
            long existingFreeHeld = 0L;
            long existingPurchasedHeld = 0L;
            for (WalletLedgerEntries entry : existingReserves) {
                if (entry.getCreditBucket() == CreditBucket.MONTHLY_FREE) {
                    existingFreeHeld += Math.abs(entry.getAmount());
                } else {
                    existingPurchasedHeld += Math.abs(entry.getAmount());
                }
            }
            return ReserveCreditsResponse.builder()
                    .quotaReservationKey(key)
                    .reserved(true)
                    .freeHeld(existingFreeHeld)
                    .purchasedHeld(existingPurchasedHeld)
                    .availableCreditsAfter(wallet.getAvailableCredits())
                    .reservedCreditsAfter(wallet.getReservedCredits())
                    .build();
        }

        // Server-side feature cost is authoritative for billed AI features
        long requiredCredits = (request.getFeatureType() == AiFeatureType.NONE)
                ? request.getAmount()
                : billingProperties.getCreditCost(request.getFeatureType());

        if (requiredCredits < 0L) {
            throw new IllegalArgumentException("Credit amount cannot be negative");
        }
        if (requiredCredits == 0L) {
            return ReserveCreditsResponse.builder()
                    .quotaReservationKey(key)
                    .reserved(true)
                    .freeHeld(0L)
                    .purchasedHeld(0L)
                    .availableCreditsAfter(wallet.getAvailableCredits())
                    .reservedCreditsAfter(wallet.getReservedCredits())
                    .build();
        }

        long openFreeHeld = ledgerRepository.sumOpenReservedByUserIdAndBucket(
                wallet.getUserId(), CreditBucket.MONTHLY_FREE
        );
        long openPurchasedHeld = ledgerRepository.sumOpenReservedByUserIdAndBucket(
                wallet.getUserId(), CreditBucket.PURCHASED
        );

        long freeAvailable = Math.max(0L, wallet.getMonthlyFreeCredits() - openFreeHeld);
        long purchasedAvailable = Math.max(0L, wallet.getPurchasedCredits() - openPurchasedHeld);
        long totalAvailable = freeAvailable + purchasedAvailable;

        if (totalAvailable < requiredCredits) {
            throw new InsufficientCreditsException(
                    "Insufficient credits for " + request.getFeatureType(),
                    totalAvailable,
                    requiredCredits
            );
        }

        // Spend expiring monthly free credits first, then purchased credits
        long freeToHold = Math.min(freeAvailable, requiredCredits);
        long purchasedToHold = requiredCredits - freeToHold;

        long runningReserved = wallet.getReservedCredits();
        LocalDateTime now = LocalDateTime.now();

        wallet.setReservedCredits(runningReserved + requiredCredits);
        walletRepository.save(wallet);

        if (freeToHold > 0L) {
            runningReserved += freeToHold;
            saveReserveEntry(
                    wallet, freeReserveKey, CreditBucket.MONTHLY_FREE, request.getFeatureType(),
                    freeToHold, runningReserved, request.getReferenceId(),
                    "Reserved " + freeToHold + " free credits for " + request.getFeatureType(), now
            );
        }

        if (purchasedToHold > 0L) {
            runningReserved += purchasedToHold;
            saveReserveEntry(
                    wallet, purchasedReserveKey, CreditBucket.PURCHASED, request.getFeatureType(),
                    purchasedToHold, runningReserved, request.getReferenceId(),
                    "Reserved " + purchasedToHold + " purchased credits for " + request.getFeatureType(), now
            );
        }

        log.info("Reserved credits userId={} key={} feature={} freeHeld={} purchasedHeld={}",
                wallet.getUserId(), key, request.getFeatureType(), freeToHold, purchasedToHold);

        return ReserveCreditsResponse.builder()
                .quotaReservationKey(key)
                .reserved(true)
                .freeHeld(freeToHold)
                .purchasedHeld(purchasedToHold)
                .availableCreditsAfter(wallet.getAvailableCredits())
                .reservedCreditsAfter(wallet.getReservedCredits())
                .build();
    }

    @Override
    @Transactional
    public void captureReservation(Long userId, String quotaReservationKey, Long referenceId) {
        validateUserId(userId);
        String key = normalizeReservationKey(quotaReservationKey);

        UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + userId));

        List<WalletLedgerEntries> reserveEntries = loadReserveEntriesOrThrow(userId, key);
        LocalDateTime now = LocalDateTime.now();
        boolean changed = false;

        for (WalletLedgerEntries reserveEntry : reserveEntries) {
            String suffix = bucketSuffix(reserveEntry.getCreditBucket());
            String captureKey = buildKey(CAPTURE_PREFIX, key, suffix);
            String releaseKey = buildKey(RELEASE_PREFIX, key, suffix);

            if (ledgerRepository.existsByIdempotencyKey(captureKey)) {
                continue;
            }
            if (ledgerRepository.existsByIdempotencyKey(releaseKey)) {
                log.warn("Reservation already released; skipping capture userId={} key={} bucket={}",
                        userId, key, reserveEntry.getCreditBucket());
                continue;
            }

            long hold = Math.abs(reserveEntry.getAmount());
            wallet.setReservedCredits(Math.max(0L, wallet.getReservedCredits() - hold));
            wallet.setTotalDebits(wallet.getTotalDebits() + hold);

            if (reserveEntry.getCreditBucket() == CreditBucket.MONTHLY_FREE) {
                wallet.setMonthlyFreeCredits(Math.max(0L, wallet.getMonthlyFreeCredits() - hold));
                recordGrantUsageFifo(userId, hold);
            } else {
                wallet.setPurchasedCredits(Math.max(0L, wallet.getPurchasedCredits() - hold));
            }

            WalletLedgerEntries captureEntry = new WalletLedgerEntries();
            captureEntry.setIdempotencyKey(captureKey);
            captureEntry.setWallet(wallet);
            captureEntry.setEntryType(WalletEntryType.CAPTURE);
            captureEntry.setCreditBucket(reserveEntry.getCreditBucket());
            captureEntry.setFeatureType(reserveEntry.getFeatureType());
            captureEntry.setAmount(-hold);
            captureEntry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
            captureEntry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
            captureEntry.setReservedBalanceAfter(wallet.getReservedCredits());
            captureEntry.setReferenceType(BillingReferenceType.AI_TASK);
            captureEntry.setReferenceId(referenceId != null ? referenceId : reserveEntry.getReferenceId());
            captureEntry.setReservedEntryId(reserveEntry.getId());
            captureEntry.setDescription("Captured " + hold + " credits for " + reserveEntry.getFeatureType());
            captureEntry.setCreatedAt(now);
            ledgerRepository.save(captureEntry);
            changed = true;
        }

        if (changed) {
            walletRepository.save(wallet);
            log.info("Captured reservation userId={} key={}", userId, key);
        }
    }

    @Override
    @Transactional
    public void releaseReservation(Long userId, String quotaReservationKey, String reason) {
        validateUserId(userId);
        String key = normalizeReservationKey(quotaReservationKey);

        UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + userId));

        List<WalletLedgerEntries> reserveEntries = loadReserveEntriesOrThrow(userId, key);
        LocalDateTime now = LocalDateTime.now();
        boolean changed = false;
        boolean releasedFreeCredits = false;

        for (WalletLedgerEntries reserveEntry : reserveEntries) {
            String suffix = bucketSuffix(reserveEntry.getCreditBucket());
            String releaseKey = buildKey(RELEASE_PREFIX, key, suffix);
            String captureKey = buildKey(CAPTURE_PREFIX, key, suffix);

            if (ledgerRepository.existsByIdempotencyKey(releaseKey)) {
                continue;
            }
            if (ledgerRepository.existsByIdempotencyKey(captureKey)) {
                log.warn("Reservation already captured; skipping release userId={} key={} bucket={}",
                        userId, key, reserveEntry.getCreditBucket());
                continue;
            }

            long hold = Math.abs(reserveEntry.getAmount());
            wallet.setReservedCredits(Math.max(0L, wallet.getReservedCredits() - hold));
            if (reserveEntry.getCreditBucket() == CreditBucket.MONTHLY_FREE) {
                releasedFreeCredits = true;
            }

            WalletLedgerEntries releaseEntry = new WalletLedgerEntries();
            releaseEntry.setIdempotencyKey(releaseKey);
            releaseEntry.setWallet(wallet);
            releaseEntry.setEntryType(WalletEntryType.RELEASE);
            releaseEntry.setCreditBucket(reserveEntry.getCreditBucket());
            releaseEntry.setFeatureType(reserveEntry.getFeatureType());
            releaseEntry.setAmount(hold);
            releaseEntry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
            releaseEntry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
            releaseEntry.setReservedBalanceAfter(wallet.getReservedCredits());
            releaseEntry.setReferenceType(BillingReferenceType.AI_TASK);
            releaseEntry.setReferenceId(reserveEntry.getReferenceId());
            releaseEntry.setReservedEntryId(reserveEntry.getId());
            releaseEntry.setDescription(
                    (reason != null && !reason.isBlank())
                            ? "Released " + hold + " credits: " + reason.trim()
                            : "Released " + hold + " credits for " + reserveEntry.getFeatureType()
            );
            releaseEntry.setCreatedAt(now);
            ledgerRepository.save(releaseEntry);
            changed = true;
        }

        if (changed) {
            walletRepository.save(wallet);
            if (releasedFreeCredits) {
                expireEligibleGrantsAfterRelease(wallet, now);
            }
            log.info("Released reservation userId={} key={} reason={}", userId, key, reason);
        }
    }

    @Override
    public int releaseExpiredReservations() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(billingProperties.getReservationTimeoutMinutes());
        List<WalletLedgerEntries> staleEntries = ledgerRepository.findExpiredOpenReservations(cutoff);

        Set<ReservationRef> uniqueReservations = new LinkedHashSet<>();
        for (WalletLedgerEntries entry : staleEntries) {
            String key = extractReservationKey(entry.getIdempotencyKey());
            if (key != null) {
                uniqueReservations.add(new ReservationRef(entry.getWallet().getUserId(), key));
            }
        }

        int releasedCount = 0;
        for (ReservationRef ref : uniqueReservations) {
            try {
                transactionTemplate.executeWithoutResult(status -> releaseReservation(
                        ref.userId(),
                        ref.reservationKey(),
                        "Reservation timed out after " + billingProperties.getReservationTimeoutMinutes() + " minutes"
                ));
                releasedCount++;
            } catch (Exception ex) {
                log.error("Failed to release expired reservation userId={} key={}: {}",
                        ref.userId(), ref.reservationKey(), ex.getMessage(), ex);
            }
        }
        return releasedCount;
    }

    private void saveReserveEntry(
            UserCreditWalletEntity wallet,
            String idempotencyKey,
            CreditBucket bucket,
            AiFeatureType featureType,
            long hold,
            long reservedBalanceAfter,
            Long referenceId,
            String description,
            LocalDateTime now
    ) {
        WalletLedgerEntries entry = new WalletLedgerEntries();
        entry.setIdempotencyKey(idempotencyKey);
        entry.setWallet(wallet);
        entry.setEntryType(WalletEntryType.RESERVE);
        entry.setCreditBucket(bucket);
        entry.setFeatureType(featureType);
        entry.setAmount(-hold);
        entry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
        entry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
        entry.setReservedBalanceAfter(reservedBalanceAfter);
        entry.setReferenceType(BillingReferenceType.AI_TASK);
        entry.setReferenceId(referenceId);
        entry.setDescription(description);
        entry.setCreatedAt(now);
        ledgerRepository.save(entry);
    }

    private List<WalletLedgerEntries> loadReserveEntriesOrThrow(Long userId, String key) {
        List<WalletLedgerEntries> reserveEntries = ledgerRepository.findByIdempotencyKeyIn(List.of(
                buildKey(RESERVE_PREFIX, key, FREE_SUFFIX),
                buildKey(RESERVE_PREFIX, key, PURCHASED_SUFFIX)
        ));
        if (reserveEntries.isEmpty()) {
            throw new ReservationNotFoundException("Credit reservation not found for key=" + key);
        }
        verifyReservationOwnership(reserveEntries, userId, key);
        return reserveEntries;
    }

    private void verifyReservationOwnership(List<WalletLedgerEntries> entries, Long userId, String key) {
        boolean ownedByUser = entries.stream()
                .allMatch(entry -> entry.getWallet().getUserId().equals(userId));
        if (!ownedByUser) {
            throw new ReservationNotFoundException("Credit reservation not found for userId=" + userId + " and key=" + key);
        }
    }

    private void recordGrantUsageFifo(Long userId, long amountToConsume) {
        long remaining = amountToConsume;
        List<MonthlyFreeCreditGrantEntity> activeGrants = grantRepository
                .findByWalletUserIdAndStatusOrderByExpiresAtAscIdAsc(userId, GrantStatus.ACTIVE);

        for (MonthlyFreeCreditGrantEntity grant : activeGrants) {
            if (remaining <= 0L) {
                break;
            }
            int grantAvailable = grant.getRemainingCredits();
            if (grantAvailable <= 0) {
                grant.setStatus(grant.getCreditsExpired() > 0 ? GrantStatus.EXPIRED : GrantStatus.EXHAUSTED);
                grantRepository.save(grant);
                continue;
            }
            int used = (int) Math.min(remaining, grantAvailable);
            grant.setCreditsUsed(grant.getCreditsUsed() + used);
            if (grant.getRemainingCredits() == 0) {
                grant.setStatus(grant.getCreditsExpired() > 0 ? GrantStatus.EXPIRED : GrantStatus.EXHAUSTED);
            }
            grantRepository.save(grant);
            remaining -= used;
        }
    }

    private void expireEligibleGrantsAfterRelease(UserCreditWalletEntity wallet, LocalDateTime now) {
        boolean walletClosed = wallet.getStatus() == WalletStatus.CLOSED;
        List<MonthlyFreeCreditGrantEntity> activeGrants = grantRepository
                .findByWalletUserIdAndStatusOrderByExpiresAtAscIdAsc(wallet.getUserId(), GrantStatus.ACTIVE);

        for (MonthlyFreeCreditGrantEntity grant : activeGrants) {
            boolean grantOverdue = !grant.getExpiresAt().isAfter(now);
            if (!walletClosed && !grantOverdue) {
                continue;
            }
            int remaining = grant.getRemainingCredits();
            if (remaining <= 0) {
                continue;
            }
            long openFreeHeld = ledgerRepository.sumOpenReservedByUserIdAndBucket(
                    wallet.getUserId(), CreditBucket.MONTHLY_FREE
            );
            long unreservedFree = Math.max(0L, wallet.getMonthlyFreeCredits() - openFreeHeld);
            int toExpire = (int) Math.min(remaining, unreservedFree);
            if (toExpire <= 0) {
                continue;
            }

            int cumulativeExpired = grant.getCreditsExpired() + toExpire;
            String prefix = walletClosed ? "close:expire:" : "expire:monthly:";
            String idempotencyKey = prefix + wallet.getUserId() + ":" + grant.getId() + ":" + cumulativeExpired;
            if (ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
                continue;
            }

            grant.setCreditsExpired(cumulativeExpired);
            if (grant.getRemainingCredits() == 0) {
                grant.setStatus(GrantStatus.EXPIRED);
            }
            grantRepository.save(grant);

            wallet.setMonthlyFreeCredits(wallet.getMonthlyFreeCredits() - toExpire);
            wallet.setTotalDebits(wallet.getTotalDebits() + toExpire);
            walletRepository.save(wallet);

            WalletLedgerEntries entry = new WalletLedgerEntries();
            entry.setIdempotencyKey(idempotencyKey);
            entry.setWallet(wallet);
            entry.setEntryType(WalletEntryType.MONTHLY_FREE_EXPIRED);
            entry.setCreditBucket(CreditBucket.MONTHLY_FREE);
            entry.setFeatureType(AiFeatureType.NONE);
            entry.setAmount(-toExpire);
            entry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
            entry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
            entry.setReservedBalanceAfter(wallet.getReservedCredits());
            entry.setReferenceType(BillingReferenceType.MONTHLY_GRANT);
            entry.setReferenceId(grant.getId());
            entry.setDescription(walletClosed
                    ? "Expired released free credits on closed wallet"
                    : "Expired released free credits for period " + YearMonth.from(grant.getBillingPeriod()));
            entry.setCreatedAt(now);
            ledgerRepository.save(entry);
        }
    }

    private String normalizeReservationKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("Quota reservation key is required");
        }
        String trimmed = rawKey.trim();
        if (trimmed.length() > MAX_RESERVATION_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "Quota reservation key must not exceed " + MAX_RESERVATION_KEY_LENGTH + " characters"
            );
        }
        return trimmed;
    }

    private String extractReservationKey(String idempotencyKey) {
        if (idempotencyKey == null || !idempotencyKey.startsWith(RESERVE_PREFIX)) {
            return null;
        }
        if (idempotencyKey.endsWith(FREE_SUFFIX)) {
            return idempotencyKey.substring(RESERVE_PREFIX.length(), idempotencyKey.length() - FREE_SUFFIX.length());
        }
        if (idempotencyKey.endsWith(PURCHASED_SUFFIX)) {
            return idempotencyKey.substring(RESERVE_PREFIX.length(), idempotencyKey.length() - PURCHASED_SUFFIX.length());
        }
        return null;
    }

    private String buildKey(String prefix, String key, String suffix) {
        return prefix + key + suffix;
    }

    private String bucketSuffix(CreditBucket bucket) {
        return (bucket == CreditBucket.MONTHLY_FREE) ? FREE_SUFFIX : PURCHASED_SUFFIX;
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid userId is required");
        }
    }
}