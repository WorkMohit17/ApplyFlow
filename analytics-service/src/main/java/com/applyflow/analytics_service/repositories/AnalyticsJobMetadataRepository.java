package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.AnalyticsJobMetadataEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalyticsJobMetadataRepository extends JpaRepository<AnalyticsJobMetadataEntity, Long> {
}