package com.applyflow.identity_service.repositories;

import com.applyflow.identity_service.entities.RefreshTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, Long> {
}