package com.applyflow.profile_service.repositories;

import com.applyflow.profile_service.entities.ProcessedKafkaEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedKafkaEventRepository extends JpaRepository<ProcessedKafkaEventEntity, String> {
}