package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.UserRequestedSkillStatsEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRequestedSkillStatsRepository extends JpaRepository<UserRequestedSkillStatsEntity, Long> {

    Optional<UserRequestedSkillStatsEntity> findByUserSummaryUserIdAndNormalizedSkill(
            Long userId,
            String normalizedSkill
    );

    @Query("""
            SELECT r
            FROM UserRequestedSkillStatsEntity r
            WHERE r.userSummary.userId = :userId
              AND (:category IS NULL OR LOWER(r.category) = LOWER(:category))
              AND (:search IS NULL
                   OR LOWER(r.skillName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(r.normalizedSkill) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<UserRequestedSkillStatsEntity> findByUserIdWithFilters(
            @Param("userId") Long userId,
            @Param("category") String category,
            @Param("search") String search,
            Pageable pageable
    );
}