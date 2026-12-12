package com.applyflow.identity_service.repositories;

import com.applyflow.identity_service.entities.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
}