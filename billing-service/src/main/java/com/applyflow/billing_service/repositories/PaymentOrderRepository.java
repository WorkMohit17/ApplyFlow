package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.PaymentOrderEntity;
import com.applyflow.billing_service.enums.PaymentOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrderEntity, Long> {

    interface PendingOrderView {
        Long getId();
        String getRazorpayOrderId();
        LocalDateTime getCreatedAt();
    }

    Optional<PaymentOrderEntity> findByIdAndUserId(Long id, Long userId);

    Page<PaymentOrderEntity> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentOrderEntity p WHERE p.id = :id")
    Optional<PaymentOrderEntity> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentOrderEntity p WHERE p.id = :id AND p.userId = :userId")
    Optional<PaymentOrderEntity> findByIdAndUserIdForUpdate(
            @Param("id") Long id,
            @Param("userId") Long userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentOrderEntity p WHERE p.razorpayOrderId = :razorpayOrderId")
    Optional<PaymentOrderEntity> findByRazorpayOrderIdForUpdate(@Param("razorpayOrderId") String razorpayOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentOrderEntity p WHERE p.razorpayOrderId = :razorpayOrderId AND p.userId = :userId")
    Optional<PaymentOrderEntity> findByRazorpayOrderIdAndUserIdForUpdate(
            @Param("razorpayOrderId") String razorpayOrderId,
            @Param("userId") Long userId
    );

    @Query("""
            SELECT p.id AS id, p.razorpayOrderId AS razorpayOrderId, p.createdAt AS createdAt
            FROM PaymentOrderEntity p
            WHERE p.status = :status
              AND p.creditsIssued = false
              AND p.razorpayOrderId IS NOT NULL
              AND p.createdAt <= :createdBefore
              AND p.createdAt >= :createdAfter
            ORDER BY p.createdAt ASC, p.id ASC
            """)
    List<PendingOrderView> findPendingOrdersForReconciliation(
            @Param("status") PaymentOrderStatus status,
            @Param("createdAfter") LocalDateTime createdAfter,
            @Param("createdBefore") LocalDateTime createdBefore,
            Pageable pageable
    );

    @Query("""
            SELECT p.id
            FROM PaymentOrderEntity p
            WHERE p.status = :status
              AND p.razorpayOrderId IS NULL
              AND p.createdAt <= :createdBefore
            ORDER BY p.createdAt ASC, p.id ASC
            """)
    List<Long> findOrphanedInitiatedOrderIds(
            @Param("status") PaymentOrderStatus status,
            @Param("createdBefore") LocalDateTime createdBefore,
            Pageable pageable
    );
}