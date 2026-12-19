package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.UserCompanyStatsEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserCompanyStatsRepository extends JpaRepository<UserCompanyStatsEntity, Long> {

    Optional<UserCompanyStatsEntity> findByUserSummaryUserIdAndCompanyName(Long userId, String companyName);

    @Query("""
            SELECT c
            FROM UserCompanyStatsEntity c
            WHERE c.userSummary.userId = :userId
              AND (:search IS NULL OR LOWER(c.companyName) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<UserCompanyStatsEntity> findByUserIdAndSearch(
            @Param("userId") Long userId,
            @Param("search") String search,
            Pageable pageable
    );
}