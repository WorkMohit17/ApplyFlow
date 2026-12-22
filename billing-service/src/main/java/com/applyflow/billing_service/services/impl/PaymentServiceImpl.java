package com.applyflow.billing_service.services.impl;

import com.applyflow.billing_service.config.BillingProperties;
import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderRequest;
import com.applyflow.billing_service.dtos.payments.CreatePaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.PaymentOrderResponse;
import com.applyflow.billing_service.dtos.payments.VerifyPaymentRequest;
import com.applyflow.billing_service.dtos.response.PageResponse;
import com.applyflow.billing_service.entities.PaymentOrderEntity;
import com.applyflow.billing_service.entities.RechargePackages;
import com.applyflow.billing_service.entities.UserCreditWalletEntity;
import com.applyflow.billing_service.entities.WalletLedgerEntries;
import com.applyflow.billing_service.enums.AiFeatureType;
import com.applyflow.billing_service.enums.BillingReferenceType;
import com.applyflow.billing_service.enums.CreditBucket;
import com.applyflow.billing_service.enums.PaymentOrderStatus;
import com.applyflow.billing_service.enums.WalletEntryType;
import com.applyflow.billing_service.enums.WalletStatus;
import com.applyflow.billing_service.exceptions.InactivePackageException;
import com.applyflow.billing_service.exceptions.InvalidPaymentSignatureException;
import com.applyflow.billing_service.exceptions.PaymentOrderNotFoundException;
import com.applyflow.billing_service.exceptions.WalletClosedException;
import com.applyflow.billing_service.exceptions.WalletNotFoundException;
import com.applyflow.billing_service.repositories.PaymentOrderRepository;
import com.applyflow.billing_service.repositories.RechargePackagesRepository;
import com.applyflow.billing_service.repositories.UserCreditWalletRepository;
import com.applyflow.billing_service.repositories.WalletLedgerEntriesRepository;
import com.applyflow.billing_service.services.PaymentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Currency;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class PaymentServiceImpl implements PaymentService {

    private static final String RAZORPAY_API_BASE_URL = "https://api.razorpay.com";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final long MIN_SUBUNITS = 100L; // Razorpay minimum ₹1.00 = 100 paise

    private final PaymentOrderRepository paymentOrderRepository;
    private final RechargePackagesRepository rechargePackagesRepository;
    private final UserCreditWalletRepository walletRepository;
    private final WalletLedgerEntriesRepository ledgerRepository;
    private final BillingProperties billingProperties;
    private final TransactionTemplate transactionTemplate;
    private final JsonMapper jsonMapper;
    private final RestClient razorpayRestClient;

    public PaymentServiceImpl(
            PaymentOrderRepository paymentOrderRepository,
            RechargePackagesRepository rechargePackagesRepository,
            UserCreditWalletRepository walletRepository,
            WalletLedgerEntriesRepository ledgerRepository,
            BillingProperties billingProperties,
            TransactionTemplate transactionTemplate,
            JsonMapper jsonMapper
    ) {
        this.paymentOrderRepository = paymentOrderRepository;
        this.rechargePackagesRepository = rechargePackagesRepository;
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.billingProperties = billingProperties;
        this.transactionTemplate = transactionTemplate;
        this.jsonMapper = jsonMapper;
        this.razorpayRestClient = RestClient.builder()
                .baseUrl(RAZORPAY_API_BASE_URL)
                .build();
    }

    @Override
    public CreatePaymentOrderResponse createPaymentOrder(Long userId, CreatePaymentOrderRequest request) {
        validateUserId(userId);
        if (request == null || !request.isPackageSelectorValid()) {
            throw new IllegalArgumentException("Provide either packageId or packageCode, not both");
        }

        String keyId = requireConfiguredSecret(billingProperties.getRazorpay().getKeyId(), "RAZORPAY_KEY_ID");
        String keySecret = requireConfiguredSecret(billingProperties.getRazorpay().getKeySecret(), "RAZORPAY_KEY_SECRET");

        // Short read check before calling Razorpay
        UserCreditWalletEntity wallet = walletRepository.findById(userId)
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + userId));
        if (wallet.getStatus() != WalletStatus.ACTIVE) {
            throw new WalletClosedException("Wallet is " + wallet.getStatus() + " for userId=" + userId);
        }

        RechargePackages pkg = resolveActivePackage(request);
        long amountInSubunits = toSubunits(pkg.getPrice(), pkg.getCurrency());
        if (amountInSubunits < MIN_SUBUNITS) {
            throw new IllegalArgumentException("Package price must be at least 1.00 " + pkg.getCurrency());
        }

        // Razorpay receipt max length is 40 chars (29 chars here)
        String receiptId = "rcpt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        int creditsToGrant = pkg.getTotalCredits();

        PaymentOrderEntity initiatedOrder = transactionTemplate.execute(status -> {
            PaymentOrderEntity order = new PaymentOrderEntity();
            order.setReceiptId(receiptId);
            order.setUserId(userId);
            order.setRechargePackage(pkg);
            order.setPackageTier(pkg.getTier());
            order.setPackageName(pkg.getName());
            order.setCreditsToGrant(creditsToGrant);
            order.setCreditsIssued(false);
            order.setAmount(pkg.getPrice());
            order.setCurrency(pkg.getCurrency());
            order.setStatus(PaymentOrderStatus.INITIATED);
            return paymentOrderRepository.save(order);
        });

        if (initiatedOrder == null) {
            throw new IllegalStateException("Failed to initialize payment order");
        }

        String razorpayOrderId;
        try {
            razorpayOrderId = callRazorpayCreateOrder(
                    keyId,
                    keySecret,
                    amountInSubunits,
                    pkg.getCurrency(),
                    receiptId,
                    userId,
                    pkg.getCode(),
                    initiatedOrder.getId()
            );
        } catch (RuntimeException ex) {
            markOrderCreationFailed(initiatedOrder.getId(), ex.getMessage());
            throw ex;
        }

        transactionTemplate.executeWithoutResult(status -> {
            PaymentOrderEntity order = paymentOrderRepository.findById(initiatedOrder.getId())
                    .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + initiatedOrder.getId()));
            order.setRazorpayOrderId(razorpayOrderId);
            order.setStatus(PaymentOrderStatus.PENDING);
            paymentOrderRepository.save(order);
        });

        log.info("Created Razorpay order razorpayOrderId={} orderId={} userId={} packageCode={}",
                razorpayOrderId, initiatedOrder.getId(), userId, pkg.getCode());

        return CreatePaymentOrderResponse.builder()
                .orderId(initiatedOrder.getId())
                .razorpayOrderId(razorpayOrderId)
                .amountInSubunits(amountInSubunits)
                .currency(pkg.getCurrency())
                .keyId(keyId)
                .packageName(pkg.getName())
                .creditsToGrant(creditsToGrant)
                .build();
    }

    @Override
    public PaymentOrderResponse verifyPayment(Long userId, VerifyPaymentRequest request) {
        validateUserId(userId);
        if (request == null) {
            throw new IllegalArgumentException("VerifyPaymentRequest must not be null");
        }
        String keySecret = requireConfiguredSecret(billingProperties.getRazorpay().getKeySecret(), "RAZORPAY_KEY_SECRET");

        return transactionTemplate.execute(status -> {
            PaymentOrderEntity order = paymentOrderRepository
                    .findByRazorpayOrderIdAndUserIdForUpdate(request.getRazorpayOrderId().trim(), userId)
                    .orElseThrow(() -> new PaymentOrderNotFoundException(
                            "Payment order not found for razorpayOrderId=" + request.getRazorpayOrderId()
                    ));

            // Always sign against the DB-stored order_id, never trusting client input alone
            String payloadToSign = order.getRazorpayOrderId() + "|" + request.getRazorpayPaymentId().trim();
            if (isSignatureValid(payloadToSign, request.getRazorpaySignature(), keySecret)) {
                throw new InvalidPaymentSignatureException("Invalid Razorpay payment signature");
            }

            if (order.isCreditsIssued() && order.getStatus() == PaymentOrderStatus.SUCCESS) {
                return toPaymentOrderResponse(order);
            }

            issueCreditsForCapturedOrder(
                    order,
                    request.getRazorpayPaymentId().trim(),
                    request.getRazorpaySignature().trim(),
                    LocalDateTime.now()
            );
            return toPaymentOrderResponse(order);
        });
    }

    @Override
    public void handleRazorpayWebhook(String rawPayload, String signatureHeader, String eventId) {
        String webhookSecret = requireConfiguredSecret(
                billingProperties.getRazorpay().getWebhookSecret(),
                "RAZORPAY_WEBHOOK_SECRET"
        );
        if (isBlank(rawPayload) || isBlank(signatureHeader)) {
            throw new InvalidPaymentSignatureException("Missing Razorpay webhook payload or signature header");
        }

        // Verify raw JSON bytes/string before parsing
        if (isSignatureValid(rawPayload, signatureHeader, webhookSecret)) {
            throw new InvalidPaymentSignatureException("Invalid Razorpay webhook signature");
        }

        JsonNode root;
        try {
            root = jsonMapper.readTree(rawPayload);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Malformed Razorpay webhook JSON payload", ex);
        }

        String eventType = readTextOrNull(root, "event");
        if (eventType == null) {
            log.warn("Ignoring Razorpay webhook without event type eventId={}", eventId);
            return;
        }

        JsonNode paymentEntity = root.path("payload").path("payment").path("entity");
        JsonNode orderEntity = root.path("payload").path("order").path("entity");

        switch (eventType) {
            case "payment.captured", "order.paid" -> {
                String razorpayOrderId = readTextOrNull(paymentEntity, "order_id");
                if (razorpayOrderId == null) {
                    razorpayOrderId = readTextOrNull(orderEntity, "id");
                }
                String razorpayPaymentId = readTextOrNull(paymentEntity, "id");
                Long paidSubunits = readLongOrNull(paymentEntity);
                processWebhookCaptured(razorpayOrderId, razorpayPaymentId, paidSubunits, eventId);
            }
            case "payment.failed" -> {
                String razorpayOrderId = readTextOrNull(paymentEntity, "order_id");
                String razorpayPaymentId = readTextOrNull(paymentEntity, "id");
                String errorDescription = readTextOrNull(paymentEntity, "error_description");
                processWebhookFailed(razorpayOrderId, razorpayPaymentId, errorDescription, eventId);
            }
            default -> log.info("Ignoring unhandled Razorpay webhook event={} eventId={}", eventType, eventId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentOrderResponse getPaymentOrder(Long userId, Long orderId) {
        validateUserId(userId);
        if (orderId == null || orderId <= 0) {
            throw new IllegalArgumentException("Valid orderId is required");
        }
        PaymentOrderEntity order = paymentOrderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + orderId));
        return toPaymentOrderResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentOrderResponse> getPaymentHistory(Long userId, Pageable pageable) {
        validateUserId(userId);
        Page<PaymentOrderResponse> page = paymentOrderRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, pageable)
                .map(this::toPaymentOrderResponse);
        return PageResponse.fromPage(page);
    }

    private void processWebhookCaptured(
            String razorpayOrderId,
            String razorpayPaymentId,
            Long paidSubunits,
            String eventId
    ) {
        if (isBlank(razorpayOrderId) || isBlank(razorpayPaymentId)) {
            log.warn("Webhook captured event missing order/payment ID eventId={}", eventId);
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            PaymentOrderEntity order = paymentOrderRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                    .orElse(null);
            if (order == null) {
                log.warn("Webhook order not found locally razorpayOrderId={} eventId={}", razorpayOrderId, eventId);
                return;
            }
            if (paidSubunits != null) {
                long expectedSubunits = toSubunits(order.getAmount(), order.getCurrency());
                if (paidSubunits != expectedSubunits) {
                    log.error("Webhook amount mismatch for orderId={} expected={} actual={} eventId={}",
                            order.getId(), expectedSubunits, paidSubunits, eventId);
                    throw new IllegalStateException("Captured payment amount does not match order amount");
                }
            }
            issueCreditsForCapturedOrder(order, razorpayPaymentId, null, LocalDateTime.now());
        });
    }

    private void processWebhookFailed(
            String razorpayOrderId,
            String razorpayPaymentId,
            String errorDescription,
            String eventId
    ) {
        if (isBlank(razorpayOrderId)) {
            log.warn("Webhook payment.failed missing order_id eventId={}", eventId);
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            PaymentOrderEntity order = paymentOrderRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                    .orElse(null);
            if (order == null) {
                return;
            }
            // Never downgrade a SUCCESS order (Razorpay may fire failed on retry before captured)
            if (order.getStatus() == PaymentOrderStatus.INITIATED || order.getStatus() == PaymentOrderStatus.PENDING) {
                order.setStatus(PaymentOrderStatus.FAILED);
                if (order.getRazorpayPaymentId() == null && !isBlank(razorpayPaymentId)) {
                    order.setRazorpayPaymentId(razorpayPaymentId);
                }
                order.setFailureReason(truncate(errorDescription));
                paymentOrderRepository.save(order);
                log.info("Marked payment order FAILED razorpayOrderId={} eventId={}", razorpayOrderId, eventId);
            }
        });
    }

    // Lock ordering: payment_orders -> user_credit_wallets everywhere to prevent deadlocks
    private void issueCreditsForCapturedOrder(
            PaymentOrderEntity order,
            String razorpayPaymentId,
            String checkoutSignature,
            LocalDateTime now
    ) {
        String idempotencyKey = "recharge:" + order.getId();
        if (order.isCreditsIssued() || ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
            if (order.getStatus() != PaymentOrderStatus.SUCCESS) {
                order.setStatus(PaymentOrderStatus.SUCCESS);
                order.setCreditsIssued(true);
                paymentOrderRepository.save(order);
            }
            return;
        }

        UserCreditWalletEntity wallet = walletRepository.findByUserIdForUpdate(order.getUserId())
                .orElseThrow(() -> new WalletNotFoundException("Credit wallet not found for userId=" + order.getUserId()));

        if (wallet.getStatus() == WalletStatus.CLOSED) {
            log.error("Payment captured for CLOSED wallet userId={} orderId={}; crediting for audit/refund review",
                    order.getUserId(), order.getId());
        }

        int creditsToGrant = order.getCreditsToGrant();
        wallet.setPurchasedCredits(wallet.getPurchasedCredits() + creditsToGrant);
        wallet.setTotalCredits(wallet.getTotalCredits() + creditsToGrant);
        walletRepository.save(wallet);

        order.setRazorpayPaymentId(razorpayPaymentId);
        if (!isBlank(checkoutSignature)) {
            order.setRazorpaySignature(checkoutSignature);
        }
        order.setStatus(PaymentOrderStatus.SUCCESS);
        order.setCreditsIssued(true);
        order.setFailureReason(null);
        order.setCapturedAt(now);
        paymentOrderRepository.save(order);

        WalletLedgerEntries entry = new WalletLedgerEntries();
        entry.setIdempotencyKey(idempotencyKey);
        entry.setWallet(wallet);
        entry.setEntryType(WalletEntryType.RECHARGE_CREDIT);
        entry.setCreditBucket(CreditBucket.PURCHASED);
        entry.setFeatureType(AiFeatureType.NONE);
        entry.setAmount(creditsToGrant);
        entry.setFreeBalanceAfter(wallet.getMonthlyFreeCredits());
        entry.setPurchasedBalanceAfter(wallet.getPurchasedCredits());
        entry.setReservedBalanceAfter(wallet.getReservedCredits());
        entry.setReferenceType(BillingReferenceType.PAYMENT_ORDER);
        entry.setReferenceId(order.getId());
        entry.setDescription("Purchased " + order.getPackageName() + " (" + creditsToGrant + " credits)");
        entry.setCreatedAt(now);
        ledgerRepository.save(entry);

        log.info("Issued {} purchased credits for orderId={} userId={} paymentId={}",
                creditsToGrant, order.getId(), order.getUserId(), razorpayPaymentId);
    }

    private String callRazorpayCreateOrder(
            String keyId,
            String keySecret,
            long amountInSubunits,
            String currency,
            String receiptId,
            Long userId,
            String packageCode,
            Long paymentOrderId
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountInSubunits);
        body.put("currency", currency);
        body.put("receipt", receiptId);
        body.put("notes", Map.of(
                "userId", String.valueOf(userId),
                "packageCode", packageCode,
                "paymentOrderId", String.valueOf(paymentOrderId)
        ));

        try {
            String rawResponse = razorpayRestClient.post()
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
            return razorpayOrderId;
        } catch (RestClientException | JacksonException ex) {
            log.error("Razorpay order creation failed orderId={} receiptId={}: {}",
                    paymentOrderId, receiptId, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to create payment order with Razorpay", ex);
        }
    }

    private void markOrderCreationFailed(Long orderId, String failureReason) {
        try {
            transactionTemplate.executeWithoutResult(status ->
                    paymentOrderRepository.findById(orderId).ifPresent(order -> {
                        order.setStatus(PaymentOrderStatus.FAILED);
                        order.setFailureReason(truncate(failureReason));
                        paymentOrderRepository.save(order);
                    })
            );
        } catch (Exception ex) {
            log.warn("Failed to mark payment orderId={} as FAILED: {}", orderId, ex.getMessage());
        }
    }

    private RechargePackages resolveActivePackage(CreatePaymentOrderRequest request) {
        RechargePackages pkg;
        if (request.getPackageId() != null) {
            pkg = rechargePackagesRepository.findById(request.getPackageId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Recharge package not found for id=" + request.getPackageId()
                    ));
        } else {
            String code = request.getPackageCode().trim().toUpperCase(Locale.ROOT);
            pkg = rechargePackagesRepository.findByCode(code)
                    .orElseThrow(() -> new IllegalArgumentException("Recharge package not found for code=" + code));
        }

        if (!pkg.isActive()) {
            throw new InactivePackageException("Recharge package is inactive: " + pkg.getCode());
        }
        return pkg;
    }

    private boolean isSignatureValid(String payload, String providedSignature, String secret) {
        if (isBlank(providedSignature)) {
            return true;
        }
        String expectedHex = computeHmacSha256Hex(payload, secret);
        String actualHex = providedSignature.trim().toLowerCase(Locale.ROOT);
        return !MessageDigest.isEqual(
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

    private long toSubunits(BigDecimal amount, String currencyCode) {
        int fractionDigits = Math.max(0, Currency.getInstance(currencyCode).getDefaultFractionDigits());
        return amount.movePointRight(fractionDigits).longValueExact();
    }

    private PaymentOrderResponse toPaymentOrderResponse(PaymentOrderEntity order) {
        return PaymentOrderResponse.builder()
                .id(order.getId())
                .receiptId(order.getReceiptId())
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(order.getRazorpayPaymentId())
                .packageId(order.getRechargePackage() != null ? order.getRechargePackage().getId() : null)
                .packageTier(order.getPackageTier())
                .packageName(order.getPackageName())
                .creditsToGrant(order.getCreditsToGrant())
                .creditsIssued(order.isCreditsIssued())
                .amount(order.getAmount())
                .currency(order.getCurrency())
                .status(order.getStatus())
                .failureReason(order.getFailureReason())
                .capturedAt(order.getCapturedAt())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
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

    private Long readLongOrNull(JsonNode parent) {
        if (parent == null || parent.isMissingNode()) {
            return null;
        }
        JsonNode node = parent.path("amount");
        if (!node.isNumber()) {
            return null;
        }
        return node.asLong();
    }

    private String requireConfiguredSecret(String value, String envName) {
        if (isBlank(value)) {
            throw new IllegalStateException("Razorpay credential '" + envName + "' is not configured");
        }
        return value.trim();
    }

    private String truncate(String value) {
        if (value == null || value.length() <= 500) {
            return value;
        }
        return value.substring(0, 500);
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid userId is required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}