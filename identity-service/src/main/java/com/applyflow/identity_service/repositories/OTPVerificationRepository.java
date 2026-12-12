package com.applyflow.identity_service.repositories;

import com.applyflow.identity_service.entities.OTPVerificationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OTPVerificationRepository extends JpaRepository<OTPVerificationEntity, Long> {
}