package com.applyflow.profile_service.repositories;

import com.applyflow.profile_service.entities.ResumeEntity;
import com.applyflow.profile_service.enums.ParsingStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ResumeRepository extends JpaRepository<ResumeEntity, Long> {

    Optional<ResumeEntity> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = "profile")
    Optional<ResumeEntity> findFirstByUserIdAndSha256AndParsingStatusNotOrderByCreatedAtDesc(
            Long userId,
            String sha256,
            ParsingStatus excludedStatus
    );

    @EntityGraph(attributePaths = "profile")
    List<ResumeEntity> findAllByUserIdOrderByCreatedAtDesc(Long userId);
}