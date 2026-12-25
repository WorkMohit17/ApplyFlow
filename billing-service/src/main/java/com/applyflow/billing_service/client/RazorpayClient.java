package com.applyflow.billing_service.client;

import com.applyflow.billing_service.config.BillingProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
public class RazorpayClient {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final BillingProperties billingProperties;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    public RazorpayClient(BillingProperties billingProperties, JsonMapper jsonMapper) {
        this.billingProperties = billingProperties;
        this.jsonMapper = jsonMapper;

        BillingProperties.Razorpay config = billingProperties.getRazorpay();
        String baseUrl = normalizeBaseUrl(config.getBaseUrl());

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(Math.max(500L, config.getConnectTimeoutMs())));
        requestFactory.setReadTimeout(Duration.ofMillis(Math.max(1000L, config.getReadTimeoutMs())));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public record RazorpayOrderResult(String id, String status, Long amount, String currency) {
    }

    public record RazorpayPaymentResult(
            String id,
            String orderId,
            String status,
            Long amount,
            String currency,
            String errorDescription
    ) {
    }

    public boolean isApiConfigured() {
        return billingProperties.getRazorpay().isApiConfigured();
    }

    public String requireKeyId() {
        return requireSecret(billingProperties.getRazorpay().getKeyId(), "RAZORPAY_KEY_ID");
    }

    public String requireKeySecret() {
        return requireSecret(billingProperties.getRazorpay().getKeySecret(), "RAZORPAY_KEY_SECRET");
    }

    public String requireWebhookSecret() {
        return requireSecret(billingProperties.getRazorpay().getWebhookSecret(), "RAZORPAY_WEBHOOK_SECRET");
    }

    public RazorpayOrderResult createOrder(
            long amountInSubunits,
            String currency,
            String receiptId,
            Map<String, String> notes
    ) {
        String keyId = requireKeyId();
        String keySecret = requireKeySecret();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountInSubunits);
        body.put("currency", currency);
        body.put("receipt", receiptId);
        if (notes != null && !notes.isEmpty()) {
            body.put("notes", notes);
        }

        try {
            String rawResponse = restClient.post()
                    .uri("/v1/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = jsonMapper.readTree(rawResponse);
            String razorpayOrderId = readTextOrNull(root, "id");
            if (isBlank(razorpayOrderId)) {
                throw new IllegalStateException("Razorpay order creation response missing order id");
            }

            return new RazorpayOrderResult(
                    razorpayOrderId,
                    readTextOrNull(root, "status"),
                    readLongOrNull(root, "amount"),
                    readTextOrNull(root, "currency")
            );
        } catch (RestClientResponseException ex) {
            String description = extractRazorpayError(ex.getResponseBodyAsString(), ex.getMessage());
            log.error("Razorpay createOrder failed [status={}, receiptId={}]: {}",
                    ex.getStatusCode().value(), receiptId, description);
            throw new IllegalStateException("Razorpay rejected order creation: " + description, ex);
        } catch (RestClientException | JacksonException ex) {
            log.error("Razorpay createOrder error [receiptId={}]: {}", receiptId, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to create payment order with Razorpay", ex);
        }
    }

    public List<RazorpayPaymentResult> fetchPaymentsForOrder(String razorpayOrderId) {
        if (isBlank(razorpayOrderId)) {
            return List.of();
        }
        String keyId = requireKeyId();
        String keySecret = requireKeySecret();

        try {
            String rawResponse = restClient.get()
                    .uri("/v1/orders/{orderId}/payments", razorpayOrderId.trim())
                    .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                    .retrieve()
                    .body(String.class);

            if (isBlank(rawResponse)) {
                return List.of();
            }

            JsonNode items = jsonMapper.readTree(rawResponse).path("items");
            if (!items.isArray() || items.isEmpty()) {
                return List.of();
            }

            List<RazorpayPaymentResult> results = new ArrayList<>(items.size());
            for (JsonNode item : items) {
                String paymentId = readTextOrNull(item, "id");
                if (paymentId == null) {
                    continue;
                }
                results.add(new RazorpayPaymentResult(
                        paymentId,
                        readTextOrNull(item, "order_id"),
                        readTextOrNull(item, "status"),
                        readLongOrNull(item, "amount"),
                        readTextOrNull(item, "currency"),
                        readTextOrNull(item, "error_description")
                ));
            }
            return results;
        } catch (RestClientResponseException ex) {
            String description = extractRazorpayError(ex.getResponseBodyAsString(), ex.getMessage());
            log.error("Razorpay fetchPaymentsForOrder failed [orderId={}, status={}]: {}",
                    razorpayOrderId, ex.getStatusCode().value(), description);
            throw new IllegalStateException("Failed to fetch payments from Razorpay: " + description, ex);
        } catch (RestClientException | JacksonException ex) {
            log.error("Razorpay fetchPaymentsForOrder error [orderId={}]: {}",
                    razorpayOrderId, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to contact Razorpay for order reconciliation", ex);
        }
    }

    public boolean verifyCheckoutSignature(
            String razorpayOrderId,
            String razorpayPaymentId,
            String providedSignature
    ) {
        if (isBlank(razorpayOrderId) || isBlank(razorpayPaymentId) || isBlank(providedSignature)) {
            return false;
        }
        String payload = razorpayOrderId.trim() + "|" + razorpayPaymentId.trim();
        return verifyHmacSha256(payload, providedSignature, requireKeySecret());
    }

    public boolean verifyWebhookSignature(String rawPayload, String providedSignature) {
        if (isBlank(rawPayload) || isBlank(providedSignature)) {
            return false;
        }
        return verifyHmacSha256(rawPayload, providedSignature, requireWebhookSecret());
    }

    private boolean verifyHmacSha256(String payload, String providedSignature, String secret) {
        String expectedHex = computeHmacSha256Hex(payload, secret);
        String actualHex = providedSignature.trim().toLowerCase(Locale.ROOT);
        return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                actualHex.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String computeHmacSha256Hex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    private String extractRazorpayError(String rawBody, String fallback) {
        if (isBlank(rawBody)) {
            return fallback;
        }
        try {
            JsonNode errorNode = jsonMapper.readTree(rawBody).path("error");
            String desc = readTextOrNull(errorNode, "description");
            String code = readTextOrNull(errorNode, "code");
            if (desc != null && code != null) {
                return "[" + code + "] " + desc;
            }
            return desc != null ? desc : fallback;
        } catch (JacksonException ex) {
            return fallback;
        }
    }

    private String readTextOrNull(JsonNode parent, String field) {
        if (parent == null || parent.isMissingNode()) {
            return null;
        }
        JsonNode node = parent.path(field);
        if (!node.isValueNode() || node.isNull()) {
            return null;
        }
        String value = node.asString("");
        return value.isBlank() ? null : value.trim();
    }

    private Long readLongOrNull(JsonNode parent, String field) {
        if (parent == null || parent.isMissingNode()) {
            return null;
        }
        JsonNode node = parent.path(field);
        return node.isNumber() ? node.asLong() : null;
    }

    private String normalizeBaseUrl(String rawUrl) {
        if (isBlank(rawUrl)) {
            throw new IllegalStateException("billing.razorpay.base-url must not be blank");
        }
        String cleaned = rawUrl.trim().replaceAll("/+$", "");
        if (!cleaned.startsWith("http://") && !cleaned.startsWith("https://")) {
            throw new IllegalStateException("Invalid billing.razorpay.base-url: " + rawUrl);
        }
        return cleaned;
    }

    private String requireSecret(String value, String envName) {
        if (isBlank(value)) {
            throw new IllegalStateException("Razorpay credential '" + envName + "' is not configured");
        }
        return value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}