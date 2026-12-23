package com.applyflow.billing_service.repositories;

import com.applyflow.billing_service.entities.RechargePackages;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RechargePackagesRepository extends JpaRepository<RechargePackages, Long> {

    List<RechargePackages> findAllByActiveTrueOrderByDisplayOrderAscIdAsc();

    Optional<RechargePackages> findByCode(String code);
}