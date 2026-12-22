package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.exceptions.QuotaExceededException;
import com.applyflow.profile_service.services.QuotaReservationClient;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@ConditionalOnProperty(name = "billing.service.enabled", havingValue = "true")
public class QuotaReservationClientImpl implements QuotaReservationClient {

    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final String CORRELATION_ID_MDC_KEY = "correlationId";
    private static final String FEATURE_RESUME_EXTRACTION = "RESUME_EXTRACTION";
    private static final String RESERVE_PATH = "/internal/v1/wallet/reserve";
    private static final String CAPTURE_PATH = "/internal/v1/wallet/capture";
    private static final String RELEASE_PATH = "/internal/v1/wallet/release";
    private static final String DEFAULT_RELEASE_REASON = "Resume extraction failed or rolled back in profile-service";

    private final RestClient restClient;
    private final JsonMapper jsonMapper;

    public QuotaReservationClientImpl(
            @Value("${app.services.billing.base-url:http://localhost:8084}") String billingBaseUrl,
            @Value("${app.services.billing.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${app.services.billing.read-timeout-ms:5000}") long readTimeoutMs,
            JsonMapper jsonMapper
    ) {
        String normalizedBaseUrl = normalizeBaseUrl(billingBaseUrl);

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(Math.max(500L, connectTimeoutMs)));
        requestFactory.setReadTimeout(Duration.ofMillis(Math.max(1000L, readTimeoutMs)));

        this.restClient = RestClient.builder()
                .baseUrl(normalizedBaseUrl)
                .requestFactory(requestFactory)
                .build();
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void reserveExtractionCredit(Long userId, Long resumeId, String quotaReservationKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("featureType", FEATURE_RESUME_EXTRACTION);
        body.put("amount", 1L); // billing-service overrides with configured RESUME_EXTRACTION cost
        body.put("quotaReservationKey", quotaReservationKey);
        if (resumeId != null && resumeId > 0) {
            body.put("referenceId", resumeId);
        }

        try {
            String rawResponse = restClient.post()
                    .uri(RESERVE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(this::applyCorrelationHeader)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            if (!isReservedTrue(rawResponse)) {
                throw new QuotaExceededException(
                        "Credit reservation was not approved by billing-service for userId=" + userId
                );
            }

            log.info("Reserved extraction credit [userId={}, resumeId={}, key={}]",
                    userId, resumeId, quotaReservationKey);
        } catch (QuotaExceededException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            int statusCode = ex.getStatusCode().value();
            String errorMessage = extractErrorMessage(
                    ex.getResponseBodyAsString(),
                    "Credit reservation rejected with status " + statusCode
            );

            if (statusCode == HttpStatus.PAYMENT_REQUIRED.value()) {
                log.warn("Insufficient credits [userId={}, resumeId={}, key={}, reason={}]",
                        userId, resumeId, quotaReservationKey, errorMessage);
                throw new QuotaExceededException(errorMessage);
            }
            if (statusCode == HttpStatus.BAD_REQUEST.value()
                    || statusCode == HttpStatus.FORBIDDEN.value()
                    || statusCode == HttpStatus.NOT_FOUND.value()) {
                log.warn("Credit reservation denied [status={}, userId={}, resumeId={}, key={}, reason={}]",
                        statusCode, userId, resumeId, quotaReservationKey, errorMessage);
                throw new BadRequestException(errorMessage);
            }

            log.error("Billing service error while reserving credit [status={}, userId={}, resumeId={}, key={}, reason={}]",
                    statusCode, userId, resumeId, quotaReservationKey, errorMessage, ex);
            throw new IllegalStateException("Billing service failed to reserve credits: " + errorMessage, ex);
        } catch (RestClientException ex) {
            log.error("Billing service unreachable while reserving credit [userId={}, resumeId={}, key={}]: {}",
                    userId, resumeId, quotaReservationKey, ex.getMessage(), ex);
            throw new IllegalStateException("Billing service unavailable for credit reservation.", ex);
        }
    }

    @Override
    public void captureExtractionCreditSilently(Long userId, Long resumeId, String quotaReservationKey) {
        if (userId == null || userId <= 0 || isBlank(quotaReservationKey)) {
            return;
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("quotaReservationKey", quotaReservationKey.trim());
        if (resumeId != null && resumeId > 0) {
            body.put("referenceId", resumeId);
        }

        try {
            restClient.post()
                    .uri(CAPTURE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(this::applyCorrelationHeader)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Captured extraction credit [userId={}, resumeId={}, key={}]",
                    userId, resumeId, quotaReservationKey);
        } catch (Exception ex) {
            log.error("Failed to capture extraction credit [userId={}, resumeId={}, key={}]: {}",
                    userId, resumeId, quotaReservationKey, ex.getMessage(), ex);
        }
    }

    @Override
    public void releaseExtractionCreditSilently(Long userId, Long resumeId, String quotaReservationKey) {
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

            log.info("Released extraction credit [userId={}, resumeId={}, key={}]",
                    userId, resumeId, quotaReservationKey);
        } catch (Exception ex) {
            log.error("Failed to release extraction credit [userId={}, resumeId={}, key={}]: {}",
                    userId, resumeId, quotaReservationKey, ex.getMessage(), ex);
        }
    }

    private void applyCorrelationHeader(HttpHeaders headers) {
        String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);
        if (!isBlank(correlationId)) {
            headers.set(CORRELATION_ID_HEADER, correlationId.trim());
        }
    }

    private String normalizeBaseUrl(String rawUrl) {
        if (isBlank(rawUrl)) {
            throw new IllegalStateException("app.services.billing.base-url must not be blank");
        }
        String cleaned = rawUrl.trim().replaceAll("/+$", "");
        if (!cleaned.startsWith("http://") && !cleaned.startsWith("https://")) {
            throw new IllegalStateException(
                    "Invalid app.services.billing.base-url '" + rawUrl
                            + "'. Expected URL starting with http:// or https:// (check for stray ':')."
            );
        }
        return cleaned;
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
            throw new IllegalStateException("Invalid response received from billing-service.", ex);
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

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}