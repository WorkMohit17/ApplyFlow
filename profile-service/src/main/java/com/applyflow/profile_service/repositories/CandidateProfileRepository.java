package com.applyflow.profile_service.repositories;

import com.applyflow.profile_service.entities.CandidateProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CandidateProfileRepository extends JpaRepository<CandidateProfileEntity, Long> {

    Optional<CandidateProfileEntity> findByUserIdAndIsActiveTrue(Long userId);

    Optional<CandidateProfileEntity> findFirstByUserIdOrderByUpdatedAtDesc(Long userId);

    Optional<CandidateProfileEntity> findByResumeIdAndUserId(Long resumeId, Long userId);

    boolean existsByUserIdAndIsActiveTrue(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE CandidateProfileEntity p
               SET p.isActive = false
             WHERE p.userId = :userId
               AND p.id <> :activeProfileId
               AND p.isActive = true
            """)
    void deactivateOtherProfiles(@Param("userId") Long userId, @Param("activeProfileId") Long activeProfileId);
}