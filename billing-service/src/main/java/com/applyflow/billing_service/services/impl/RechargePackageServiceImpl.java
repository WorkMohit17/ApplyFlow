package com.applyflow.billing_service.services.impl;

import com.applyflow.billing_service.dtos.response.RechargePackageResponse;
import com.applyflow.billing_service.entities.RechargePackages;
import com.applyflow.billing_service.mappers.PaymentMapper;
import com.applyflow.billing_service.repositories.RechargePackagesRepository;
import com.applyflow.billing_service.services.RechargePackageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RechargePackageServiceImpl implements RechargePackageService {

    private final RechargePackagesRepository rechargePackagesRepository;
    private final PaymentMapper paymentMapper;

    @Override
    @Transactional(readOnly = true)
    public List<RechargePackageResponse> getActivePackages() {
        return paymentMapper.toPackageResponseList(
                rechargePackagesRepository.findAllByActiveTrueOrderByDisplayOrderAscIdAsc()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public RechargePackageResponse getPackageById(Long packageId) {
        if (packageId == null || packageId <= 0) {
            throw new IllegalArgumentException("Valid packageId is required");
        }
        RechargePackages pkg = rechargePackagesRepository.findById(packageId)
                .orElseThrow(() -> new IllegalArgumentException("Recharge package not found for id=" + packageId));
        return paymentMapper.toPackageResponse(pkg);
    }

    @Override
    @Transactional(readOnly = true)
    public RechargePackageResponse getPackageByCode(String packageCode) {
        if (packageCode == null || packageCode.isBlank()) {
            throw new IllegalArgumentException("Package code is required");
        }
        String normalizedCode = packageCode.trim().toUpperCase(Locale.ROOT);
        RechargePackages pkg = rechargePackagesRepository.findByCode(normalizedCode)
                .orElseThrow(() -> new IllegalArgumentException("Recharge package not found for code=" + normalizedCode));
        return paymentMapper.toPackageResponse(pkg);
    }
}