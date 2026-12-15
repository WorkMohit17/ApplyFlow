package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.ResumeJobComparisonEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ResumeJobComparisonRepository extends JpaRepository<ResumeJobComparisonEntity, Long> {

    Optional<ResumeJobComparisonEntity> findByUserIdAndResumeIdAndJobPostingId(
            Long userId,
            Long resumeId,
            Long jobPostingId
    );

    Optional<ResumeJobComparisonEntity> findByIdAndUserId(Long id, Long userId);

    Page<ResumeJobComparisonEntity> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
}