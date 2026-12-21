package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.UserMissingSkillStatsEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserMissingSkillStatsRepository extends JpaRepository<UserMissingSkillStatsEntity, Long> {

    Optional<UserMissingSkillStatsEntity> findByUserSummaryUserIdAndNormalizedSkill(
            Long userId,
            String normalizedSkill
    );

    @Query("""
            SELECT m
            FROM UserMissingSkillStatsEntity m
            WHERE m.userSummary.userId = :userId
              AND (:category IS NULL OR LOWER(m.category) = LOWER(:category))
              AND (:search IS NULL
                   OR LOWER(m.skillName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(m.normalizedSkill) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<UserMissingSkillStatsEntity> findByUserIdWithFilters(
            @Param("userId") Long userId,
            @Param("category") String category,
            @Param("search") String search,
            Pageable pageable
    );
}