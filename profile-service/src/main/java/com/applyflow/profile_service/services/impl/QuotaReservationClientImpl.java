package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.services.QuotaReservationClient;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Slf4j
@Service
public class QuotaReservationClientImpl implements QuotaReservationClient {

    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final String CORRELATION_ID_MDC_KEY = "correlationId";
    private static final String FEATURE_RESUME_EXTRACTION = "RESUME_EXTRACTION";

    private final RestClient restClient;

    @Value("${billing.service.enabled}")
    private boolean billingEnabled;

    public QuotaReservationClientImpl(
            RestClient.Builder restClientBuilder,
            @Value("${app.services.billing.base-url}") String billingBaseUrl
    ) {
        this.restClient = restClientBuilder
                .baseUrl(billingBaseUrl)
                .build();
    }

    @Override
    public void reserveExtractionCredit(Long userId, Long resumeId, String quotaReservationKey) {

        if (!billingEnabled) {
            log.info("Skipping billing-service quota call (billing.service.enabled=false) for userId={}", userId);
            return;
        }

        QuotaActionRequest payload = new QuotaActionRequest(
                userId,
                resumeId,
                quotaReservationKey,
                FEATURE_RESUME_EXTRACTION
        );

        try {
            restClient.post()
                    .uri("/api/v1/internal/billing/quotas/reserve")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);
                        if (correlationId != null && !correlationId.isBlank()) {
                            headers.set(CORRELATION_ID_HEADER, correlationId);
                        }
                    })
                    .body(payload)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
                        throw new BadRequestException(
                                "Insufficient credits or invalid quota reservation for userId=" + userId
                        );
                    })
                    .toBodilessEntity();

            log.info("Reserved extraction credit userId={} resumeId={} reservationKey={}",
                    userId, resumeId, quotaReservationKey);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (RestClientException ex) {
            log.error("Billing service error while reserving credit userId={} resumeId={} reservationKey={}: {}",
                    userId, resumeId, quotaReservationKey, ex.getMessage(), ex);
            throw new IllegalStateException("Billing service unavailable for credit reservation.", ex);
        }
    }

    @Override
    public void releaseExtractionCredit(Long userId, Long resumeId, String quotaReservationKey) {

        if (!billingEnabled) {
            log.info("Skipping billing-service quota call (billing.service.enabled=false) for userId={}", userId);
            return;
        }

        QuotaActionRequest payload = new QuotaActionRequest(
                userId,
                resumeId,
                quotaReservationKey,
                FEATURE_RESUME_EXTRACTION
        );

        try {
            restClient.post()
                    .uri("/api/v1/internal/billing/quotas/release")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);
                        if (correlationId != null && !correlationId.isBlank()) {
                            headers.set(CORRELATION_ID_HEADER, correlationId);
                        }
                    })
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Released extraction credit userId={} resumeId={} reservationKey={}",
                    userId, resumeId, quotaReservationKey);
        } catch (Exception ex) {
            log.error("Failed to release extraction credit userId={} resumeId={} reservationKey={}: {}",
                    userId, resumeId, quotaReservationKey, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to release extraction credit in billing-service.", ex);
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    private static class QuotaActionRequest {
        private Long userId;
        private Long resumeId;
        private String quotaReservationKey;
        private String featureType;
    }
}