package com.applyflow.billing_service.mappers;

import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.dtos.response.ReserveCreditsResponse;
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
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class WalletMapper {

    public WalletBalanceResponse toBalanceResponse(UserCreditWalletEntity wallet) {
        if (wallet == null) {
            return null;
        }
        return WalletBalanceResponse.builder()
                .monthlyFreeCredits(wallet.getMonthlyFreeCredits())
                .purchasedCredits(wallet.getPurchasedCredits())
                .totalAvailableCredits(wallet.getAvailableCredits())
                .reservedCredits(wallet.getReservedCredits())
                .status(wallet.getStatus())
                .lastFreeGrantPeriod(wallet.getLastFreeGrantPeriod())
                .build();
    }

    public WalletTransactionResponse toTransactionResponse(WalletLedgerEntries entry) {
        if (entry == null) {
            return null;
        }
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

    public PageResponse<WalletTransactionResponse> toPagedTransactionResponse(Page<WalletLedgerEntries> page) {
        if (page == null) {
            return PageResponse.of(List.of(), 0, 0, 0L, 0);
        }
        List<WalletTransactionResponse> content = page.getContent()
                .stream()
                .map(this::toTransactionResponse)
                .toList();

        return PageResponse.of(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public ReserveCreditsResponse toReserveCreditsResponse(
            String quotaReservationKey,
            long freeHeld,
            long purchasedHeld,
            UserCreditWalletEntity wallet
    ) {
        return ReserveCreditsResponse.builder()
                .quotaReservationKey(quotaReservationKey)
                .reserved(true)
                .freeHeld(freeHeld)
                .purchasedHeld(purchasedHeld)
                .availableCreditsAfter(wallet.getAvailableCredits())
                .reservedCreditsAfter(wallet.getReservedCredits())
                .build();
    }

    public UserCreditWalletEntity toNewWalletEntity(Long userId, String currency, WalletStatus status) {
        UserCreditWalletEntity wallet = new UserCreditWalletEntity();
        wallet.setUserId(userId);
        wallet.setMonthlyFreeCredits(0L);
        wallet.setPurchasedCredits(0L);
        wallet.setReservedCredits(0L);
        wallet.setTotalCredits(0L);
        wallet.setTotalDebits(0L);
        wallet.setCurrency(currency);
        wallet.setStatus(status);
        return wallet;
    }

    public ProcessedKafkaEventEntity toProcessedEventEntity(
            String eventId,
            String topic,
            LocalDateTime processedAt
    ) {
        ProcessedKafkaEventEntity processed = new ProcessedKafkaEventEntity();
        processed.setEventId(eventId.trim());
        processed.setTopic(topic);
        processed.setProcessedAt(processedAt != null ? processedAt : LocalDateTime.now());
        return processed;
    }

    public MonthlyFreeCreditGrantEntity toMonthlyGrantEntity(
            UserCreditWalletEntity wallet,
            LocalDate billingPeriod,
            int creditsGranted,
            LocalDateTime grantedAt
    ) {
        MonthlyFreeCreditGrantEntity grant = new MonthlyFreeCreditGrantEntity();
        grant.setWallet(wallet);
        grant.setBillingPeriod(billingPeriod);
        grant.setCreditsGranted(creditsGranted);
        grant.setCreditsUsed(0);
        grant.setCreditsExpired(0);
        grant.setStatus(GrantStatus.ACTIVE);
        grant.setGrantedAt(grantedAt);
        grant.setExpiresAt(billingPeriod.plusMonths(1).atStartOfDay());
        return grant;
    }

    public WalletLedgerEntries toLedgerEntry(
            UserCreditWalletEntity wallet,
            String idempotencyKey,
            WalletEntryType entryType,
            CreditBucket creditBucket,
            AiFeatureType featureType,
            long amount,
            long reservedBalanceAfter,
            BillingReferenceType referenceType,
            Long referenceId,
            Long reservedEntryId,
            String description,
            LocalDateTime createdAt
    ) {
        WalletLedgerEntries entry = new WalletLedgerEntries();
        entry.setIdempotencyKey(idempotencyKey);
        entry.setWallet(wallet);
        entry.setEntryType(entryType);
        entry.setCreditBucket(creditBucket);
        entry.setFeatureType(featureType != null ? featureType : AiFeatureType.NONE);
        entry.setAmount(amount);
        entry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
        entry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
        entry.setReservedBalanceAfter(reservedBalanceAfter);
        entry.setReferenceType(referenceType);
        entry.setReferenceId(referenceId);
        entry.setReservedEntryId(reservedEntryId);
        entry.setDescription(description);
        entry.setCreatedAt(createdAt);
        return entry;
    }
}