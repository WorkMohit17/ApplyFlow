package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.ProcessedKafkaEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedKafkaEventRepository extends JpaRepository<ProcessedKafkaEventEntity, String> {
}