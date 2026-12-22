package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.UserCreditWalletEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserCreditWalletRepository extends JpaRepository<UserCreditWalletEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM UserCreditWalletEntity w WHERE w.userId = :userId")
    Optional<UserCreditWalletEntity> findByUserIdForUpdate(@Param("userId") Long userId);
}