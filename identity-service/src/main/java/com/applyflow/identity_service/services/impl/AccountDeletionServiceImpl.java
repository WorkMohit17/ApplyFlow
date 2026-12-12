package com.applyflow.identity_service.services.impl;

import com.applyflow.identity_service.dtos.AccountDeletionResponse;
import com.applyflow.identity_service.entities.DeletedAccountTombstoneEntity;
import com.applyflow.identity_service.entities.UserEntity;
import com.applyflow.identity_service.enums.UserStatus;
import com.applyflow.identity_service.exceptions.ResourceNotFoundException;
import com.applyflow.identity_service.publisher.IdentityEventPublisher;
import com.applyflow.identity_service.repositories.DeletedAccountTombstoneRepository;
import com.applyflow.identity_service.repositories.RefreshTokenRepository;
import com.applyflow.identity_service.repositories.UserRepository;
import com.applyflow.identity_service.services.AccountDeletionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountDeletionServiceImpl implements AccountDeletionService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DeletedAccountTombstoneRepository tombstoneRepository;
    private final IdentityEventPublisher identityEventPublisher;
    private final TransactionTemplate transactionTemplate;

    @Override
    public AccountDeletionResponse deleteAccount(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }

        Optional<DeletedAccountTombstoneEntity> existingTombstone = tombstoneRepository.findById(userId);
        if (existingTombstone.isPresent()) {
            return new AccountDeletionResponse(userId, "DELETED", true, existingTombstone.get().getDeletedAt());
        }

        LocalDateTime now = LocalDateTime.now();

        AccountDeletionResponse response = transactionTemplate.execute(status -> {
            Optional<DeletedAccountTombstoneEntity> doubleCheck = tombstoneRepository.findById(userId);
            if (doubleCheck.isPresent()) {
                return new AccountDeletionResponse(userId, "DELETED", true, doubleCheck.get().getDeletedAt());
            }

            UserEntity user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

            if (user.getStatus() == UserStatus.DELETED) {
                tombstoneRepository.save(new DeletedAccountTombstoneEntity(userId, now));
                return new AccountDeletionResponse(userId, "DELETED", false, now);
            }

            refreshTokenRepository.revokeAllActiveByUserId(userId, now);

            UserEntity managedUser = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

            managedUser.setEmail("deleted_" + userId + "@anonymized.applyflow.local");
            managedUser.setFullName("Deleted User");
            managedUser.setPasswordHash("DELETED_" + UUID.randomUUID());
            managedUser.setStatus(UserStatus.DELETED);
            userRepository.save(managedUser);

            tombstoneRepository.save(new DeletedAccountTombstoneEntity(userId, now));

            return new AccountDeletionResponse(userId, "DELETED", false, now);
        });

        if (response != null && !response.isAlreadyDeleted()) {
            identityEventPublisher.publishUserDeleted(userId, response.getDeletedAt());
        }

        return response;
    }
}