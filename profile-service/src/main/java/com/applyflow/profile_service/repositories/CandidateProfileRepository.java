package com.applyflow.profile_service.repositories;

import com.applyflow.profile_service.entities.CandidateProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CandidateProfileRepository extends JpaRepository<CandidateProfileEntity, Long> {
}