package com.applyflow.identity_service.repositories;

import com.applyflow.identity_service.entities.RefreshTokenEntity;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, Long> {

    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshTokenEntity rt
               SET rt.revoked = true,
                   rt.revokedAt = :revokedAt
             WHERE rt.user.id = :userId
               AND rt.revoked = false
            """)
    int revokeAllActiveByUserId(@Param("userId") Long userId, @Param("revokedAt") LocalDateTime revokedAt);

    @Modifying
    @Transactional
    @Query(value = "DELETE FROM refresh_tokens WHERE expires_at < NOW()", nativeQuery = true)
    int deleteExpiredTokens();
}