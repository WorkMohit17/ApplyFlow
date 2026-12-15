package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.SavedJobEntity;
import com.applyflow.job_service.enums.SavedJobStatus;
import com.applyflow.job_service.enums.WorkMode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SavedJobRepository extends JpaRepository<SavedJobEntity, Long> {

    Optional<SavedJobEntity> findByUserIdAndJobPostingId(Long userId, Long jobPostingId);

    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company", "jobApplication"})
    Optional<SavedJobEntity> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company", "jobApplication"})
    Page<SavedJobEntity> findByUserId(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company", "jobApplication"})
    Page<SavedJobEntity> findByUserIdAndSavedJobStatus(Long userId, SavedJobStatus savedJobStatus, Pageable pageable);

    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company", "jobApplication"})
    Page<SavedJobEntity> findByUserIdAndJobPosting_WorkMode(Long userId, WorkMode workMode, Pageable pageable);

    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company", "jobApplication"})
    @Query("""
            SELECT sj
            FROM SavedJobEntity sj
            WHERE sj.userId = :userId
              AND (:status IS NULL OR sj.savedJobStatus = :status)
              AND (:workMode IS NULL OR sj.jobPosting.workMode = :workMode)
            """)
    Page<SavedJobEntity> findAllByUserWithFilters(
            @Param("userId") Long userId,
            @Param("status") SavedJobStatus status,
            @Param("workMode") WorkMode workMode,
            Pageable pageable
    );
}