package com.applyflow.identity_service.services;

import com.applyflow.identity_service.entities.UserEntity;
import io.jsonwebtoken.Claims;

public interface JwtService {
    Long getUserIdFromRefreshToken(String token);
    Claims parsePasswordResetToken(String token);
    String generateAccessToken(UserEntity user);
    String generateRefreshToken(UserEntity user);
    String generatePasswordResetToken(UserEntity user, String passwordHashFingerprint);
    Long getUserIdFromToken(String token);
}
