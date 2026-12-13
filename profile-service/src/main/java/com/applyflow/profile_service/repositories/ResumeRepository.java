package com.applyflow.profile_service.repositories;

import com.applyflow.profile_service.entities.ResumeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeRepository extends JpaRepository<ResumeEntity, Long> {
}