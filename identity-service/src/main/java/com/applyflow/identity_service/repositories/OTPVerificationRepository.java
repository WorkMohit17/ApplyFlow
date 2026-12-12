package com.applyflow.identity_service.repositories;

import com.applyflow.identity_service.entities.OTPVerificationEntity;
import com.applyflow.identity_service.enums.OTPPurpose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OTPVerificationRepository extends JpaRepository<OTPVerificationEntity, Long> {
    Optional<OTPVerificationEntity> findByEmailAndPurpose(String email, OTPPurpose purpose);
}