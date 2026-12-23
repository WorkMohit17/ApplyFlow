package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.PaymentOrderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrderEntity, Long> {

    Optional<PaymentOrderEntity> findByIdAndUserId(Long id, Long userId);

    Page<PaymentOrderEntity> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentOrderEntity p WHERE p.razorpayOrderId = :razorpayOrderId")
    Optional<PaymentOrderEntity> findByRazorpayOrderIdForUpdate(@Param("razorpayOrderId") String razorpayOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentOrderEntity p WHERE p.razorpayOrderId = :razorpayOrderId AND p.userId = :userId")
    Optional<PaymentOrderEntity> findByRazorpayOrderIdAndUserIdForUpdate(
            @Param("razorpayOrderId") String razorpayOrderId,
            @Param("userId") Long userId
    );
}