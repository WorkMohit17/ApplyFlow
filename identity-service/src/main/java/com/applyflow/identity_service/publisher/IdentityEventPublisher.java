package com.applyflow.identity_service.publisher;

import com.applyflow.identity_service.entities.UserEntity;

import java.time.LocalDateTime;

public interface IdentityEventPublisher {

    void publishUserRegistered(UserEntity user);
    void publishUserDeleted(Long userId, LocalDateTime deletedAt);
}