package com.applyflow.job_service.analytics;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Slf4j
@Component
@ConditionalOnProperty(name = "analytics-service-enabled", havingValue = "true", matchIfMissing = true)
public class HttpAnalyticsServiceClient implements AnalyticsServiceClient {

    private static final String CORRELATION_ID_MDC_KEY = "correlationId";
    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final String SAVED_JOB_DECREMENT_PATH = "/api/v1/internal/v1/analytics/saved-jobs/decrement";
    private static final String APPLICATION_DECREMENT_PATH = "/api/v1/internal/v1/analytics/applications/decrement";

    private final RestClient restClient;

    private record DecrementSavedJobPayload(
            Long userId,
            Long savedJobId,
            Long jobPostingId
    ) {
    }

    private record DecrementApplicationSubmittedPayload(
            Long userId,
            Long applicationId,
            Long jobPostingId,
            String companyName
    ) {
    }

    public HttpAnalyticsServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.services.analytics.base-url}") String baseUrl,
            @Value("${app.services.analytics.connect-timeout-ms}") long connectTimeoutMs,
            @Value("${app.services.analytics.read-timeout-ms}") long readTimeoutMs
    ) {
        String normalizedBaseUrl = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        this.restClient = restClientBuilder
                .baseUrl(normalizedBaseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public void decrementSavedJobCountSilently(Long userId, Long savedJobId, Long jobPostingId) {
        DecrementSavedJobPayload payload = new DecrementSavedJobPayload(userId, savedJobId, jobPostingId);
        try {
            RestClient.RequestBodySpec request = restClient.post()
                    .uri(SAVED_JOB_DECREMENT_PATH)
                    .contentType(MediaType.APPLICATION_JSON);

            String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                request.header(CORRELATION_ID_HEADER, correlationId);
            }

            request.body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Notified analytics-service to decrement saved jobs [userId={}, savedJobId={}, jobPostingId={}]",
                    userId, savedJobId, jobPostingId);
        } catch (Exception ex) {
            log.warn("Failed to notify analytics-service to decrement saved jobs [userId={}, savedJobId={}, jobPostingId={}]: {}",
                    userId, savedJobId, jobPostingId, ex.getMessage());
        }
    }

    @Override
    public void decrementApplicationSubmittedSilently(
            Long userId,
            Long applicationId,
            Long jobPostingId,
            String companyName
    ) {
        DecrementApplicationSubmittedPayload payload = new DecrementApplicationSubmittedPayload(
                userId, applicationId, jobPostingId, companyName
        );
        try {
            RestClient.RequestBodySpec request = restClient.post()
                    .uri(APPLICATION_DECREMENT_PATH)
                    .contentType(MediaType.APPLICATION_JSON);

            String correlationId = MDC.get(CORRELATION_ID_MDC_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                request.header(CORRELATION_ID_HEADER, correlationId);
            }

            request.body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Notified analytics-service to decrement submitted applications [userId={}, applicationId={}, company={}]",
                    userId, applicationId, companyName);
        } catch (Exception ex) {
            log.warn("Failed to notify analytics-service to decrement submitted applications [userId={}, applicationId={}, company={}]: {}",
                    userId, applicationId, companyName, ex.getMessage());
        }
    }
}