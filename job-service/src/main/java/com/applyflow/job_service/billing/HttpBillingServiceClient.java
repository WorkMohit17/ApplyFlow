package com.applyflow.job_service.billing;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
@ConditionalOnProperty(name = "billing-service-enabled", havingValue = "true")
public class HttpBillingServiceClient implements BillingServiceClient {

    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final String CORRELATION_ID_MDC_KEY = "correlationId";
    private static final String RESERVE_PATH = "/internal/v1/wallet/reserve";
    private static final String CAPTURE_PATH = "/internal/v1/wallet/capture";
    private static final String RELEASE_PATH = "/internal/v1/wallet/release";
    private static final String DEFAULT_RELEASE_REASON = "AI task failed or rolled back in job-service";

    private final RestClient restClient;
    private final JsonMapper jsonMapper;

    public HttpBillingServiceClient(
            @Value("${app.services.billing.base-url:http://localhost:8084}") String billingBaseUrl,
            @Value("${app.services.billing.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${app.services.billing.read-timeout-ms:5000}") long readTimeoutMs,
            JsonMapper jsonMapper
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(Math.max(500L, connectTimeoutMs)));
        requestFactory.setReadTimeout(Duration.ofMillis(Math.max(1000L, readTimeoutMs)));

        this.restClient = RestClient.builder()
                .baseUrl(billingBaseUrl)
                .requestFactory(requestFactory)
                .build();
        this.jsonMapper = jsonMapper;
    }

    @Override
    public QuotaReservationResult consumeOrReserveQuota(
            Long userId,
            String featureType,
            String quotaReservationKey,
            String resourceReference,
            boolean allowPaidCredits
    ) {
        String billingFeatureType = normalizeFeatureType(featureType);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("featureType", billingFeatureType);
        body.put("amount", 1L); // billing-service overrides with configured feature cost
        body.put("quotaReservationKey", quotaReservationKey);

        Long referenceId = parsePositiveLongOrNull(resourceReference);
        if (referenceId != null) {
            body.put("referenceId", referenceId);
        }

        try {
            String rawResponse = restClient.post()
                    .uri(RESERVE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(this::applyCorrelationHeader)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            boolean reserved = isReservedTrue(rawResponse);
            if (!reserved) {
                log.warn("Billing service did not approve reservation [userId={}, feature={}, key={}]",
                        userId, billingFeatureType, quotaReservationKey);
                return new QuotaReservationResult(
                        false,
                        quotaReservationKey,
                        "Credit reservation was not approved by billing-service"
                );
            }

            log.info("Reserved billing credits [userId={}, feature={}, key={}, allowPaidCredits={}]",
                    userId, billingFeatureType, quotaReservationKey, allowPaidCredits);
            return new QuotaReservationResult(true, quotaReservationKey, "Credits reserved");
        } catch (RestClientResponseException ex) {
            int statusCode = ex.getStatusCode().value();
            String errorMessage = extractErrorMessage(
                    ex.getResponseBodyAsString(),
                    "Credit reservation rejected with status " + statusCode
            );

            if (statusCode == HttpStatus.PAYMENT_REQUIRED.value()
                    || statusCode == HttpStatus.FORBIDDEN.value()
                    || statusCode == HttpStatus.NOT_FOUND.value()) {
                log.warn("Credit reservation denied [status={}, userId={}, feature={}, key={}, reason={}]",
                        statusCode, userId, billingFeatureType, quotaReservationKey, errorMessage);
                return new QuotaReservationResult(false, quotaReservationKey, errorMessage);
            }

            log.error("Billing service error while reserving credits [status={}, userId={}, feature={}, key={}, reason={}]",
                    statusCode, userId, billingFeatureType, quotaReservationKey, errorMessage, ex);
            throw new IllegalStateException("Billing service failed to reserve credits: " + errorMessage, ex);
        } catch (RestClientException ex) {
            log.error("Billing service unreachable while reserving credits [userId={}, feature={}, key={}]: {}",
                    userId, billingFeatureType, quotaReservationKey, ex.getMessage(), ex);
            throw new IllegalStateException("Billing service unavailable for credit reservation", ex);
        }
    }

    @Override
    public void captureQuotaSilently(Long userId, String quotaReservationKey, Long referenceId) {
        if (userId == null || userId <= 0 || isBlank(quotaReservationKey)) {
            return;
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("quotaReservationKey", quotaReservationKey.trim());
        if (referenceId != null && referenceId > 0) {
            body.put("referenceId", referenceId);
        }

        try {
            restClient.post()
                    .uri(CAPTURE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(this::applyCorrelationHeader)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Captured billing credits [userId={}, key={}, referenceId={}]",
                    userId, quotaReservationKey, referenceId);
        } catch (Exception ex) {
            log.error("Failed to capture billing credits [userId={}, key={}, referenceId={}]: {}",
                    userId, quotaReservationKey, referenceId, ex.getMessage(), ex);
        }
    }

    @Override
    public void releaseOrRefundQuotaSilently(Long userId, String quotaReservationKey) {
        if (userId == null || userId <= 0 || isBlank(quotaReservationKey)) {
            return;
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("quotaReservationKey", quotaReservationKey.trim());
        body.put("reason", DEFAULT_RELEASE_REASON);

        try {
            restClient.post()
                    .uri(RELEASE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(this::applyCorrelationHeader)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Released billing credits [userId={}, key={}]", userId, quotaReservationKey);
        } catch (Exception ex) {
            log.error("Failed to release billing credits [userId={}, key={}]: {}",
                    userId, quotaReservationKey, ex.getMessage(), ex);
        }
    }

    private void applyCorrelationHeader(HttpHeaders headers) {
        String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);
        if (!isBlank(correlationId)) {
            headers.set(CORRELATION_ID_HEADER, correlationId.trim());
        }
    }

    private String normalizeFeatureType(String featureType) {
        if (isBlank(featureType)) {
            throw new IllegalArgumentException("Feature type is required for billing reservation");
        }
        String normalized = featureType.trim().toUpperCase(Locale.ROOT);
        if ("JOB_COMPARISON".equals(normalized)) {
            return "RESUME_COMPARISON";
        }
        return normalized;
    }

    private boolean isReservedTrue(String rawResponse) {
        if (isBlank(rawResponse)) {
            return false;
        }
        try {
            JsonNode root = jsonMapper.readTree(rawResponse);
            JsonNode reservedNode = root.path("data").path("reserved");
            return reservedNode.isBoolean() && reservedNode.booleanValue();
        } catch (JacksonException ex) {
            log.error("Failed to parse billing-service reserve response: {}", ex.getMessage());
            throw new IllegalStateException("Invalid response received from billing-service", ex);
        }
    }

    private String extractErrorMessage(String rawBody, String fallback) {
        if (isBlank(rawBody)) {
            return fallback;
        }
        try {
            JsonNode errorNode = jsonMapper.readTree(rawBody).path("error");
            JsonNode messageNode = errorNode.path("message");
            String message = (messageNode.isValueNode() && !messageNode.isNull())
                    ? messageNode.asString("")
                    : "";
            if (isBlank(message)) {
                return fallback;
            }
            JsonNode subErrors = errorNode.path("subErrors");
            if (subErrors.isArray() && !subErrors.isEmpty()) {
                StringBuilder details = new StringBuilder(message.trim()).append(" (");
                for (int i = 0; i < subErrors.size(); i++) {
                    if (i > 0) {
                        details.append(", ");
                    }
                    JsonNode item = subErrors.get(i);
                    details.append(item.isValueNode() && !item.isNull() ? item.asString("") : "");
                }
                return details.append(')').toString();
            }
            return message.trim();
        } catch (JacksonException ex) {
            return fallback;
        }
    }

    private Long parsePositiveLongOrNull(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            long parsed = Long.parseLong(value.trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}