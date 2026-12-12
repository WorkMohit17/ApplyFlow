package com.applyflow.identity_service.services.impl;

import com.applyflow.identity_service.dtos.AccountDeletionResponse;
import com.applyflow.identity_service.entities.DeletedAccountTombstoneEntity;
import com.applyflow.identity_service.entities.UserEntity;
import com.applyflow.identity_service.enums.UserStatus;
import com.applyflow.identity_service.repositories.DeletedAccountTombstoneRepository;
import com.applyflow.identity_service.repositories.RefreshTokenRepository;
import com.applyflow.identity_service.repositories.UserRepository;
import com.applyflow.identity_service.services.AccountDeletionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AccountDeletionServiceImpl implements AccountDeletionService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DeletedAccountTombstoneRepository tombstoneRepository;

    private final TransactionTemplate transactionTemplate;

    @Override
    public AccountDeletionResponse deleteAccount(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }

        Optional<DeletedAccountTombstoneEntity> existingTombstone = tombstoneRepository.findById(userId);
        if (existingTombstone.isPresent()) {
            LocalDateTime deletedAt = existingTombstone.get().getDeletedAt();
            return new AccountDeletionResponse(userId, "DELETED", true, deletedAt);
        }

        LocalDateTime now = LocalDateTime.now();

        return transactionTemplate.execute(status -> {
            Optional<DeletedAccountTombstoneEntity> doubleCheck = tombstoneRepository.findById(userId);
            if (doubleCheck.isPresent()) {
                return new AccountDeletionResponse(userId, "DELETED", true, doubleCheck.get().getDeletedAt());
            }

            UserEntity user = userRepository.findById(userId).orElse(null);
            if (user == null || user.getStatus() == UserStatus.DELETED) {
                tombstoneRepository.save(new DeletedAccountTombstoneEntity(userId, now));
                return new AccountDeletionResponse(userId, "DELETED", true, now);
            }

            int revokedSessions = refreshTokenRepository.revokeAllActiveByUserId(userId, now);

            user.setEmail("deleted_" + userId + "@anonymized.applyflow.local");
            user.setFullName("Deleted User");
            user.setPasswordHash(null);
            user.setStatus(UserStatus.DELETED);
            user.setRefreshTokens(null);
            userRepository.save(user);

            tombstoneRepository.save(new DeletedAccountTombstoneEntity(userId, now));

            return new AccountDeletionResponse(userId, "DELETED", false, now);
        });
    }
}
