package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.MonthlyFreeCreditGrantEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MonthlyFreeCreditGrantRepository extends JpaRepository<MonthlyFreeCreditGrantEntity, Long> {
}
