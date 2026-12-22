package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.ProcessedKafkaEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedKafkaEventRepository extends JpaRepository<ProcessedKafkaEventEntity, String> {
}