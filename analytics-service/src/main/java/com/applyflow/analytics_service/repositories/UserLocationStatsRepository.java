package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.UserLocationStatsEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserLocationStatsRepository extends JpaRepository<UserLocationStatsEntity, Long> {

    Optional<UserLocationStatsEntity> findByUserSummaryUserIdAndLocation(Long userId, String location);

    @Query("""
            SELECT l
            FROM UserLocationStatsEntity l
            WHERE l.userSummary.userId = :userId
              AND (:search IS NULL OR LOWER(l.location) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<UserLocationStatsEntity> findByUserIdAndSearch(
            @Param("userId") Long userId,
            @Param("search") String search,
            Pageable pageable
    );
}