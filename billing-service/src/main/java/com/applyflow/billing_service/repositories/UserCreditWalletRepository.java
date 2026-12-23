package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.UserCreditWalletEntity;
import com.applyflow.billing_service.enums.WalletStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface UserCreditWalletRepository extends JpaRepository<UserCreditWalletEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM UserCreditWalletEntity w WHERE w.userId = :userId")
    Optional<UserCreditWalletEntity> findByUserIdForUpdate(@Param("userId") Long userId);

    @Query("""
            SELECT w.userId
            FROM UserCreditWalletEntity w
            WHERE w.status = :status
              AND (w.lastFreeGrantPeriod IS NULL OR w.lastFreeGrantPeriod < :billingPeriod)
              AND w.userId > :afterUserId
            ORDER BY w.userId ASC
            """)
    List<Long> findEligibleUserIdsForMonthlyGrant(
            @Param("status") WalletStatus status,
            @Param("billingPeriod") LocalDate billingPeriod,
            @Param("afterUserId") Long afterUserId,
            Pageable pageable
    );
}