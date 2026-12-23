package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.WalletLedgerEntries;
import com.applyflow.billing_service.enums.CreditBucket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface WalletLedgerEntriesRepository extends JpaRepository<WalletLedgerEntries, Long> {

    Page<WalletLedgerEntries> findByWalletUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<WalletLedgerEntries> findByIdempotencyKeyIn(Collection<String> idempotencyKeys);

    @Query("""
            SELECT COALESCE(SUM(ABS(r.amount)), 0)
            FROM WalletLedgerEntries r
            WHERE r.wallet.userId = :userId
              AND r.entryType = com.applyflow.billing_service.enums.WalletEntryType.RESERVE
              AND r.creditBucket = :bucket
              AND NOT EXISTS (
                  SELECT 1
                  FROM WalletLedgerEntries s
                  WHERE s.reservedEntryId = r.id
                    AND s.entryType IN (
                        com.applyflow.billing_service.enums.WalletEntryType.CAPTURE,
                        com.applyflow.billing_service.enums.WalletEntryType.RELEASE
                    )
              )
            """)
    long sumOpenReservedByUserIdAndBucket(
            @Param("userId") Long userId,
            @Param("bucket") CreditBucket bucket
    );

    @Query("""
            SELECT r
            FROM WalletLedgerEntries r
            JOIN FETCH r.wallet w
            WHERE r.entryType = com.applyflow.billing_service.enums.WalletEntryType.RESERVE
              AND r.createdAt <= :cutoff
              AND NOT EXISTS (
                  SELECT 1
                  FROM WalletLedgerEntries s
                  WHERE s.reservedEntryId = r.id
                    AND s.entryType IN (
                        com.applyflow.billing_service.enums.WalletEntryType.CAPTURE,
                        com.applyflow.billing_service.enums.WalletEntryType.RELEASE
                    )
              )
            ORDER BY r.createdAt ASC, r.id ASC
            """)
    List<WalletLedgerEntries> findExpiredOpenReservations(@Param("cutoff") LocalDateTime cutoff);
}