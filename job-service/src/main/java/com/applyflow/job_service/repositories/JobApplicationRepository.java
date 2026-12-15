package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.JobApplicationEntity;
import com.applyflow.job_service.enums.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JobApplicationRepository extends JpaRepository<JobApplicationEntity, Long> {

    boolean existsByUserIdAndSavedJobId(Long userId, Long savedJobId);

    boolean existsByUserIdAndJobPostingId(Long userId, Long jobPostingId);

    Optional<JobApplicationEntity> findByUserIdAndSavedJobId(Long userId, Long savedJobId);

    Optional<JobApplicationEntity> findByUserIdAndJobPostingId(Long userId, Long jobPostingId);

    @EntityGraph(attributePaths = {"savedJob", "jobPosting", "jobPosting.company"})
    Optional<JobApplicationEntity> findWithDetailsByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"savedJob", "jobPosting", "jobPosting.company"})
    @Query("""
            SELECT ja
            FROM JobApplicationEntity ja
            WHERE ja.userId = :userId
              AND (:status IS NULL OR ja.status = :status)
              AND (:companyName IS NULL OR LOWER(ja.companyName) LIKE LOWER(CONCAT('%', :companyName, '%')))
            """)
    Page<JobApplicationEntity> findAllByUserWithFilters(
            @Param("userId") Long userId,
            @Param("status") ApplicationStatus status,
            @Param("companyName") String companyName,
            Pageable pageable
    );
}