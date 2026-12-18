package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.SkillEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SkillRepository extends JpaRepository<SkillEntity, Long> {

    Optional<SkillEntity> findBySlug(String slug);

    Optional<SkillEntity> findFirstByNameIgnoreCase(String name);
}