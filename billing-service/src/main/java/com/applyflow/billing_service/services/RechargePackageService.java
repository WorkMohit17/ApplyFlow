package com.applyflow.billing_service.services;

import com.applyflow.billing_service.dtos.response.RechargePackageResponse;

import java.util.List;

public interface RechargePackageService {

    List<RechargePackageResponse> getActivePackages();
    RechargePackageResponse getPackageById(Long packageId);
    RechargePackageResponse getPackageByCode(String packageCode);
}