package com.applyflow.identity_service.services;

import com.applyflow.identity_service.entities.UserEntity;

public interface JwtService {
    String generateAccessToken(UserEntity user);
    String generateRefreshToken(UserEntity user);
    String generatePasswordResetToken(UserEntity user, String passwordHashFingerprint);
    Long getUserIdFromToken(String token);
}
