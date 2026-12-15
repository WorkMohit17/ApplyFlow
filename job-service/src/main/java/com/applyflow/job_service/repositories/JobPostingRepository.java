package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.JobPostingEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JobPostingRepository extends JpaRepository<JobPostingEntity, Long> {

    Optional<JobPostingEntity> findByUrlHash(String urlHash);

    Optional<JobPostingEntity> findFirstByContentHashOrderByCreatedAtAsc(String contentHash);

    @Query("""
            SELECT DISTINCT jp
            FROM JobPostingEntity jp
            LEFT JOIN FETCH jp.company
            LEFT JOIN FETCH jp.jobPostingSkills jps
            LEFT JOIN FETCH jps.skill
            WHERE jp.id = :jobPostingId
            """)
    Optional<JobPostingEntity> findByIdWithDetails(@Param("jobPostingId") Long jobPostingId);
}