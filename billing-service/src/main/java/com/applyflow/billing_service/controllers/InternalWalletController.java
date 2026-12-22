package com.applyflow.billing_service.controllers;

import com.applyflow.billing_service.dtos.request.CaptureCreditsRequest;
import com.applyflow.billing_service.dtos.request.ReleaseCreditsRequest;
import com.applyflow.billing_service.dtos.request.ReserveCreditsRequest;
import com.applyflow.billing_service.dtos.response.ReserveCreditsResponse;
import com.applyflow.billing_service.services.CreditReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/wallet")
@RequiredArgsConstructor
public class InternalWalletController {

    private final CreditReservationService creditReservationService;

    @PostMapping("/reserve")
    public ResponseEntity<ReserveCreditsResponse> reserveCredits(
            @Valid @RequestBody ReserveCreditsRequest request
    ) {
        return ResponseEntity.ok(creditReservationService.reserveCredits(request));
    }

    @PostMapping("/capture")
    public ResponseEntity<Void> captureCredits(
            @Valid @RequestBody CaptureCreditsRequest request
    ) {
        creditReservationService.captureReservation(
                request.getUserId(),
                request.getQuotaReservationKey(),
                request.getReferenceId()
        );
        return ResponseEntity.ok().build();
    }

    @PostMapping("/release")
    public ResponseEntity<Void> releaseCredits(
            @Valid @RequestBody ReleaseCreditsRequest request
    ) {
        creditReservationService.releaseReservation(
                request.getUserId(),
                request.getQuotaReservationKey(),
                request.getReason()
        );
        return ResponseEntity.ok().build();
    }
}