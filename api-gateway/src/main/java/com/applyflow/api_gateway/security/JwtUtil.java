package com.applyflow.api_gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Component
public class JwtUtil {

    private static final String TOKEN_PURPOSE_CLAIM = "purpose";
    private static final String PURPOSE_ACCESS = "ACCESS";

    @Value("${jwt.secret.key}")
    private String jwtSecretKey;

    private SecretKey getSecretKey() {
        return Keys.hmacShaKeyFor(jwtSecretKey.getBytes(StandardCharsets.UTF_8));
    }

    public Long validateAccessTokenAndExtractUserId(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String purpose = claims.get(TOKEN_PURPOSE_CLAIM, String.class);
        if (!PURPOSE_ACCESS.equals(purpose)) {
            throw new JwtException("Invalid token purpose for API access.");
        }

        if (claims.get("email", String.class) == null) {
            throw new JwtException("Refresh token cannot be used as an access token.");
        }

        String subject = claims.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new JwtException("Token subject (userId) is missing.");
        }

        return Long.valueOf(subject);
    }
}