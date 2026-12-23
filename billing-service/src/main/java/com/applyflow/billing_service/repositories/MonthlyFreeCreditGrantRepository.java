package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.MonthlyFreeCreditGrantEntity;
import com.applyflow.billing_service.enums.GrantStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MonthlyFreeCreditGrantRepository extends JpaRepository<MonthlyFreeCreditGrantEntity, Long> {

    Optional<MonthlyFreeCreditGrantEntity> findByWalletUserIdAndBillingPeriod(Long userId, LocalDate billingPeriod);

    List<MonthlyFreeCreditGrantEntity> findByWalletUserIdAndStatusOrderByExpiresAtAscIdAsc(
            Long userId,
            GrantStatus status
    );

    @Query("SELECT g.id FROM MonthlyFreeCreditGrantEntity g WHERE g.status = :status AND g.expiresAt <= :now")
    List<Long> findIdsByStatusAndExpiresAtLessThanEqual(
            @Param("status") GrantStatus status,
            @Param("now") LocalDateTime now
    );
}