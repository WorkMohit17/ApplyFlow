package com.applyflow.billing_service.services.impl;

import com.applyflow.billing_service.config.BillingProperties;
import com.applyflow.billing_service.dtos.events.UserDeletedEventDTO;
import com.applyflow.billing_service.dtos.events.UserRegisteredEventDTO;
import com.applyflow.billing_service.dtos.events.envelopes.UserDeletedEnvelope;
import com.applyflow.billing_service.dtos.events.envelopes.UserRegisteredEnvelope;
import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.dtos.response.WalletBalanceResponse;
import com.applyflow.billing_service.dtos.response.WalletTransactionResponse;
import com.applyflow.billing_service.entities.MonthlyFreeCreditGrantEntity;
import com.applyflow.billing_service.entities.ProcessedKafkaEventEntity;
import com.applyflow.billing_service.entities.UserCreditWalletEntity;
import com.applyflow.billing_service.entities.WalletLedgerEntries;
import com.applyflow.billing_service.enums.AiFeatureType;
import com.applyflow.billing_service.enums.BillingReferenceType;
import com.applyflow.billing_service.enums.CreditBucket;
import com.applyflow.billing_service.enums.GrantStatus;
import com.applyflow.billing_service.enums.WalletEntryType;
import com.applyflow.billing_service.enums.WalletStatus;
import com.applyflow.billing_service.exceptions.WalletClosedException;
import com.applyflow.billing_service.exceptions.WalletNotFoundException;
import com.applyflow.billing_service.repositories.MonthlyFreeCreditGrantRepository;
import com.applyflow.billing_service.repositories.ProcessedKafkaEventRepository;
import com.applyflow.billing_service.repositories.UserCreditWalletRepository;
import com.applyflow.billing_service.repositories.WalletLedgerEntriesRepository;
import com.applyflow.billing_service.services.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {

    private final UserCreditWalletRepository walletRepository;
    private final MonthlyFreeCreditGrantRepository grantRepository;
    private final WalletLedgerEntriesRepository ledgerRepository;
    private final ProcessedKafkaEventRepository processedKafkaEventRepository;
    private final BillingProperties billingProperties;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getWalletBalance(Long userId) {
        validateUserId(userId);
        UserCreditWalletEntity wallet = walletRepository.findById(userId)
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + userId));

        return WalletBalanceResponse.builder()
                .monthlyFreeCredits(wallet.getMonthlyFreeCredits())
                .purchasedCredits(wallet.getPurchasedCredits())
                .totalAvailableCredits(wallet.getAvailableCredits())
                .reservedCredits(wallet.getReservedCredits())
                .status(wallet.getStatus())
                .lastFreeGrantPeriod(wallet.getLastFreeGrantPeriod())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WalletTransactionResponse> getTransactions(Long userId, Pageable pageable) {
        validateUserId(userId);
        if (!walletRepository.existsById(userId)) {
            throw new WalletNotFoundException("Credit wallet not found for userId=" + userId);
        }

        Page<WalletTransactionResponse> page = ledgerRepository
                .findByWalletUserIdOrderByCreatedAtDescIdDesc(userId, pageable)
                .map(this::toTransactionResponse);

        return PageResponse.fromPage(page);
    }

    @Override
    @Transactional
    public void provisionWalletForRegisteredUser(UserRegisteredEnvelope envelope, String topic) {
        if (envelope == null || isBlank(envelope.getEventId()) || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid user-registered event envelope on topic: " + topic);
        }

        UserRegisteredEventDTO event = envelope.getData();
        validateUserId(event.getUserId());

        if (processedKafkaEventRepository.existsById(envelope.getEventId())) {
            log.info("Skipping duplicate user-registered eventId={}", envelope.getEventId());
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        recordProcessedEvent(envelope.getEventId(), topic, now);

        UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(event.getUserId())
                .orElseGet(() -> createNewWallet(event.getUserId(), WalletStatus.ACTIVE));

        // Guard against out-of-order events: never resurrect a wallet closed by user-deleted
        if (wallet.getStatus() == WalletStatus.CLOSED) {
            log.warn("Wallet already CLOSED for userId={}; skipping provisioning for eventId={}",
                    event.getUserId(), envelope.getEventId());
            return;
        }

        LocalDate currentBillingPeriod = LocalDate.now().withDayOfMonth(1);
        grantMonthlyFreeCreditsIfEligible(wallet, currentBillingPeriod, now);
        log.info("Provisioned wallet for registered userId={}, period={}", event.getUserId(), currentBillingPeriod);
    }

    @Override
    @Transactional
    public void closeWalletForDeletedUser(UserDeletedEnvelope envelope, String topic) {
        if (envelope == null || isBlank(envelope.getEventId()) || envelope.getData() == null) {
            throw new IllegalArgumentException("Invalid user-deleted event envelope on topic: " + topic);
        }

        UserDeletedEventDTO event = envelope.getData();
        validateUserId(event.getUserId());

        if (processedKafkaEventRepository.existsById(envelope.getEventId())) {
            log.info("Skipping duplicate user-deleted eventId={}", envelope.getEventId());
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        recordProcessedEvent(envelope.getEventId(), topic, now);

        Optional<UserCreditWalletEntity> existingOpt = walletRepository.findByUserIdForUpdate(event.getUserId());
        if (existingOpt.isEmpty()) {
            // Create CLOSED tombstone so a delayed user-registered event cannot reopen it
            createNewWallet(event.getUserId(), WalletStatus.CLOSED);
            log.info("Created CLOSED tombstone wallet for deleted userId={}", event.getUserId());
            return;
        }

        UserCreditWalletEntity wallet = existingOpt.get();
        if (wallet.getStatus() == WalletStatus.CLOSED) {
            log.info("Wallet already CLOSED for userId={}; eventId={}", event.getUserId(), envelope.getEventId());
            return;
        }

        wallet.setStatus(WalletStatus.CLOSED);
        List<MonthlyFreeCreditGrantEntity> activeGrants = grantRepository
                .findByWalletUserIdAndStatusOrderByExpiresAtAscIdAsc(wallet.getUserId(), GrantStatus.ACTIVE);

        for (MonthlyFreeCreditGrantEntity grant : activeGrants) {
            expireSingleGrant(wallet, grant, "close:expire:", "Expired remaining free credits on account deletion", now);
        }

        walletRepository.save(wallet);
        log.info("Soft-closed wallet for deleted userId={}", event.getUserId());
    }

    @Override
    @Transactional
    public void grantCurrentMonthFreeCredits(Long userId) {
        validateUserId(userId);
        UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + userId));

        if (wallet.getStatus() != WalletStatus.ACTIVE) {
            throw new WalletClosedException("Cannot grant monthly credits to " + wallet.getStatus() + " wallet for userId=" + userId);
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDate currentBillingPeriod = now.toLocalDate().withDayOfMonth(1);
        grantMonthlyFreeCreditsIfEligible(wallet, currentBillingPeriod, now);
    }

    @Override
    public int expireOverdueMonthlyGrants() {
        LocalDateTime now = LocalDateTime.now();
        List<Long> overdueGrantIds = grantRepository
                .findIdsByStatusAndExpiresAtLessThanEqual(GrantStatus.ACTIVE, now);

        int processedCount = 0;
        for (Long grantId : overdueGrantIds) {
            try {
                Boolean processed = transactionTemplate.execute(status -> {
                    Optional<MonthlyFreeCreditGrantEntity> grantOpt = grantRepository.findById(grantId);
                    if (grantOpt.isEmpty()) {
                        return false;
                    }
                    Long userId = grantOpt.get().getWallet().getUserId();
                    UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(userId).orElse(null);
                    if (wallet == null) {
                        return false;
                    }
                    MonthlyFreeCreditGrantEntity grant = grantRepository.findById(grantId).orElse(null);
                    if (grant == null || grant.getStatus() != GrantStatus.ACTIVE || grant.getExpiresAt().isAfter(now)) {
                        return false;
                    }

                    return expireSingleGrant(
                            wallet,
                            grant,
                            "expire:monthly:",
                            "Monthly free credits expired for period " + YearMonth.from(grant.getBillingPeriod()),
                            now
                    );
                });

                if (Boolean.TRUE.equals(processed)) {
                    processedCount++;
                }
            } catch (Exception ex) {
                log.error("Failed to expire overdue monthly grantId={}: {}", grantId, ex.getMessage(), ex);
            }
        }
        return processedCount;
    }

    private UserCreditWalletEntity createNewWallet(Long userId, WalletStatus status) {
        UserCreditWalletEntity wallet = new UserCreditWalletEntity();
        wallet.setUserId(userId);
        wallet.setMonthlyFreeCredits(0L);
        wallet.setPurchasedCredits(0L);
        wallet.setReservedCredits(0L);
        wallet.setTotalCredits(0L);
        wallet.setTotalDebits(0L);
        wallet.setCurrency(billingProperties.getDefaultCurrency());
        wallet.setStatus(status);
        return walletRepository.saveAndFlush(wallet);
    }

    private void recordProcessedEvent(String eventId, String topic, LocalDateTime now) {
        ProcessedKafkaEventEntity processed = new ProcessedKafkaEventEntity();
        processed.setEventId(eventId.trim());
        processed.setTopic(topic);
        processed.setProcessedAt(now);
        processedKafkaEventRepository.saveAndFlush(processed);
    }

    private void grantMonthlyFreeCreditsIfEligible(
            UserCreditWalletEntity wallet,
            LocalDate billingPeriod,
            LocalDateTime now
    ) {
        int freeCredits = billingProperties.getMonthlyFreeCredits();
        if (freeCredits <= 0) {
            return;
        }

        Long userId = wallet.getUserId();
        String yearMonth = YearMonth.from(billingPeriod).toString();
        String idempotencyKey = "grant:monthly:" + userId + ":" + yearMonth;

        if (grantRepository.findByWalletUserIdAndBillingPeriod(userId, billingPeriod).isPresent()
                || ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
            return;
        }

        MonthlyFreeCreditGrantEntity grant = new MonthlyFreeCreditGrantEntity();
        grant.setWallet(wallet);
        grant.setBillingPeriod(billingPeriod);
        grant.setCreditsGranted(freeCredits);
        grant.setCreditsUsed(0);
        grant.setCreditsExpired(0);
        grant.setStatus(GrantStatus.ACTIVE);
        grant.setGrantedAt(now);
        grant.setExpiresAt(billingPeriod.plusMonths(1).atStartOfDay());
        MonthlyFreeCreditGrantEntity savedGrant = grantRepository.saveAndFlush(grant);

        wallet.setMonthlyFreeCredits(wallet.getMonthlyFreeCredits() + freeCredits);
        wallet.setTotalCredits(wallet.getTotalCredits() + freeCredits);
        wallet.setLastFreeGrantPeriod(billingPeriod);
        walletRepository.save(wallet);

        WalletLedgerEntries entry = new WalletLedgerEntries();
        entry.setIdempotencyKey(idempotencyKey);
        entry.setWallet(wallet);
        entry.setEntryType(WalletEntryType.MONTHLY_FREE_GRANT);
        entry.setCreditBucket(CreditBucket.MONTHLY_FREE);
        entry.setFeatureType(AiFeatureType.NONE);
        entry.setAmount(freeCredits);
        entry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
        entry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
        entry.setReservedBalanceAfter(wallet.getReservedCredits());
        entry.setReferenceType(BillingReferenceType.MONTHLY_GRANT);
        entry.setReferenceId(savedGrant.getId());
        entry.setDescription("Monthly free credit grant for " + yearMonth);
        entry.setCreatedAt(now);
        ledgerRepository.save(entry);
    }

    private boolean expireSingleGrant(
            UserCreditWalletEntity wallet,
            MonthlyFreeCreditGrantEntity grant,
            String keyPrefix,
            String description,
            LocalDateTime now
    ) {
        int remaining = grant.getRemainingCredits();
        if (remaining <= 0) {
            grant.setStatus(grant.getCreditsExpired() > 0 ? GrantStatus.EXPIRED : GrantStatus.EXHAUSTED);
            grantRepository.save(grant);
            return true;
        }

        // Only expire unreserved free credits so in-flight captures never underflow monthlyFreeCredits
        long openFreeHeld = ledgerRepository.sumOpenReservedByUserIdAndBucket(
                wallet.getUserId(), CreditBucket.MONTHLY_FREE
        );
        long unreservedFree = Math.max(0L, wallet.getMonthlyFreeCredits() - openFreeHeld);
        int toExpire = (int) Math.min(remaining, unreservedFree);

        if (toExpire <= 0) {
            log.debug("Deferring expiration for grantId={} userId={}; {} free credits still reserved",
                    grant.getId(), wallet.getUserId(), openFreeHeld);
            return false;
        }

        int cumulativeExpired = grant.getCreditsExpired() + toExpire;
        String idempotencyKey = keyPrefix + wallet.getUserId() + ":" + grant.getId() + ":" + cumulativeExpired;
        if (ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
            return false;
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
        entry.setDescription(description);
        entry.setCreatedAt(now);
        ledgerRepository.save(entry);
        return true;
    }

    private WalletTransactionResponse toTransactionResponse(WalletLedgerEntries entry) {
        return WalletTransactionResponse.builder()
                .id(entry.getId())
                .entryType(entry.getEntryType())
                .creditBucket(entry.getCreditBucket())
                .featureType(entry.getFeatureType())
                .amount(entry.getAmount())
                .freeBalanceAfter(entry.getFreeBalanceAfter())
                .purchasedBalanceAfter(entry.getPurchasedBalanceAfter())
                .reservedBalanceAfter(entry.getReservedBalanceAfter())
                .referenceType(entry.getReferenceType())
                .referenceId(entry.getReferenceId())
                .description(entry.getDescription())
                .createdAt(entry.getCreatedAt())
                .build();
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid userId is required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}