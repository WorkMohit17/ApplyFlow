package com.applyflow.billing_service.controllers;

import com.applyflow.billing_service.dtos.response.RechargePackageResponse;
import com.applyflow.billing_service.services.RechargePackageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/billing/packages")
@RequiredArgsConstructor
public class RechargePackageController {

    private final RechargePackageService rechargePackageService;

    @GetMapping
    public ResponseEntity<List<RechargePackageResponse>> getActivePackages() {
        return ResponseEntity.ok(rechargePackageService.getActivePackages());
    }
}