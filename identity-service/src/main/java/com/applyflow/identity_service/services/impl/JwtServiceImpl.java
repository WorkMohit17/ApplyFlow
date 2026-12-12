package com.applyflow.identity_service.services.impl;

import com.applyflow.identity_service.entities.UserEntity;
import com.applyflow.identity_service.services.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class JwtServiceImpl implements JwtService {

    private static final String TOKEN_PURPOSE_CLAIM = "purpose";
    private static final String PURPOSE_ACCESS = "ACCESS";
    private static final String PURPOSE_REFRESH = "REFRESH";
    private static final String PURPOSE_PASSWORD_RESET = "PASSWORD_RESET";
    private static final long PASSWORD_RESET_EXPIRATION_MS = 1000L * 60 * 10;

    @Value("${jwt.secret.key}")
    private String jwtSecretKey;

    @Value("${jwt.access-token.expiration-ms}")
    private long accessTokenExpirationMs;

    @Value("${jwt.refresh-token.expiration-days}")
    private long refreshTokenExpirationDays;

    private SecretKey getSecretKey() {
        return Keys.hmacShaKeyFor(jwtSecretKey.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String generateAccessToken(UserEntity user) {
        return Jwts.builder()
                .subject(user.getId().toString())
                .claim(TOKEN_PURPOSE_CLAIM, PURPOSE_ACCESS)
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + accessTokenExpirationMs))
                .signWith(getSecretKey())
                .compact();
    }

    @Override
    public String generateRefreshToken(UserEntity user) {
        long refreshValidityMs = refreshTokenExpirationDays * 24L * 60L * 60L * 1000L;
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getId().toString())
                .claim(TOKEN_PURPOSE_CLAIM, PURPOSE_REFRESH)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + refreshValidityMs))
                .signWith(getSecretKey())
                .compact();
    }

    @Override
    public String generatePasswordResetToken(UserEntity user, String passwordHashFingerprint) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getId().toString())
                .claim(TOKEN_PURPOSE_CLAIM, PURPOSE_PASSWORD_RESET)
                .claim("pwd_fp", passwordHashFingerprint)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + PASSWORD_RESET_EXPIRATION_MS))
                .signWith(getSecretKey())
                .compact();
    }

    @Override
    public Long getUserIdFromToken(String token) {
        Claims claims = parseClaims(token);
        if (!PURPOSE_ACCESS.equals(claims.get(TOKEN_PURPOSE_CLAIM, String.class))) {
            throw new JwtException("Invalid token purpose for access authentication.");
        }
        return Long.valueOf(claims.getSubject());
    }

    @Override
    public Long getUserIdFromRefreshToken(String token) {
        Claims claims = parseClaims(token);
        if (!PURPOSE_REFRESH.equals(claims.get(TOKEN_PURPOSE_CLAIM, String.class))) {
            throw new JwtException("Invalid token purpose for refresh token.");
        }
        return Long.valueOf(claims.getSubject());
    }

    @Override
    public Claims parsePasswordResetToken(String token) {
        Claims claims = parseClaims(token);
        if (!PURPOSE_PASSWORD_RESET.equals(claims.get(TOKEN_PURPOSE_CLAIM, String.class))) {
            throw new JwtException("Invalid token purpose for password reset.");
        }
        return claims;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}