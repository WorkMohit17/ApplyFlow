package com.applyflow.analytics_service.repositories;

import com.applyflow.analytics_service.entities.UserAnalyticsSummaryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAnalyticsSummaryRepository extends JpaRepository<UserAnalyticsSummaryEntity, Long> {
}