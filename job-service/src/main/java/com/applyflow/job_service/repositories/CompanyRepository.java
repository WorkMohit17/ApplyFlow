package com.applyflow.job_service.repositories;

import com.applyflow.job_service.entities.CompanyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CompanyRepository extends JpaRepository<CompanyEntity, Long> {

    Optional<CompanyEntity> findByNormalizedName(String normalizedName);

    Optional<CompanyEntity> findFirstByDomainIgnoreCase(String domain);
}