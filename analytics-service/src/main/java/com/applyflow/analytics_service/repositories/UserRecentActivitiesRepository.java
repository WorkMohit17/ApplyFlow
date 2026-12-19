package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.UserRecentActivitiesEntity;
import com.applyflow.analytics_service.enums.ActivityReferenceType;
import com.applyflow.analytics_service.enums.ActivityType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface UserRecentActivitiesRepository extends JpaRepository<UserRecentActivitiesEntity, Long> {

    @Query("""
            SELECT a
            FROM UserRecentActivitiesEntity a
            WHERE a.userSummary.userId = :userId
              AND (:activityType IS NULL OR a.activityType = :activityType)
              AND (:referenceType IS NULL OR a.referenceType = :referenceType)
              AND (:from IS NULL OR a.occurredAt >= :from)
              AND (:to IS NULL OR a.occurredAt <= :to)
            """)
    Page<UserRecentActivitiesEntity> findByUserIdWithFilters(
            @Param("userId") Long userId,
            @Param("activityType") ActivityType activityType,
            @Param("referenceType") ActivityReferenceType referenceType,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable
    );
}