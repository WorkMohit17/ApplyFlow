package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.JobCaptureEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JobCaptureRepository extends JpaRepository<JobCaptureEntity, Long> {
    Optional<JobCaptureEntity> findByIdempotencyKey(String idempotencyKey);
    Optional<JobCaptureEntity> findFirstByJobPostingIdOrderByCapturedAtDesc(Long jobPostingId);
}
