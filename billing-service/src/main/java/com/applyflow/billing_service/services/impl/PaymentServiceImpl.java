package com.applyflow.billing_service.services.impl;

import com.applyflow.billing_service.client.RazorpayClient;
import com.applyflow.billing_service.client.RazorpayClient.RazorpayOrderResult;
import com.applyflow.billing_service.client.RazorpayClient.RazorpayPaymentResult;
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
import com.applyflow.billing_service.mappers.PaymentMapper;
import com.applyflow.billing_service.mappers.WalletMapper;
import com.applyflow.billing_service.repositories.PaymentOrderRepository;
import com.applyflow.billing_service.repositories.PaymentOrderRepository.PendingOrderView;
import com.applyflow.billing_service.repositories.ProcessedKafkaEventRepository;
import com.applyflow.billing_service.repositories.RechargePackagesRepository;
import com.applyflow.billing_service.repositories.UserCreditWalletRepository;
import com.applyflow.billing_service.repositories.WalletLedgerEntriesRepository;
import com.applyflow.billing_service.services.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final long MIN_SUBUNITS = 100L; // Razorpay minimum ₹1.00 = 100 paise
    private static final String WEBHOOK_EVENT_KEY_PREFIX = "rzp:";
    private static final int MAX_EVENT_ID_LENGTH = 64;
    private static final int RECONCILE_BATCH_SIZE = 50;
    private static final int ORPHAN_INITIATED_TIMEOUT_MINUTES = 15;
    private static final int RECONCILE_LOOKBACK_HOURS = 24;

    private final PaymentOrderRepository paymentOrderRepository;
    private final RechargePackagesRepository rechargePackagesRepository;
    private final UserCreditWalletRepository walletRepository;
    private final WalletLedgerEntriesRepository ledgerRepository;
    private final ProcessedKafkaEventRepository processedEventRepository;
    private final BillingProperties billingProperties;
    private final RazorpayClient razorpayClient;
    private final PaymentMapper paymentMapper;
    private final WalletMapper walletMapper;
    private final TransactionTemplate transactionTemplate;
    private final JsonMapper jsonMapper;

    @Override
    public CreatePaymentOrderResponse createPaymentOrder(Long userId, CreatePaymentOrderRequest request) {
        validateUserId(userId);
        if (request == null || !request.isPackageSelectorValid()) {
            throw new IllegalArgumentException("Provide either packageId or packageCode, not both");
        }

        // Fail fast before inserting any DB row if Razorpay credentials are missing
        String keyId = razorpayClient.requireKeyId();
        razorpayClient.requireKeySecret();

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

        // Razorpay caps receipt length at 40 characters (29 chars here)
        String receiptId = "rcpt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);

        PaymentOrderEntity initiatedOrder = transactionTemplate.execute(status ->
                paymentOrderRepository.save(paymentMapper.toInitiatedOrderEntity(userId, pkg, receiptId))
        );

        if (initiatedOrder == null) {
            throw new IllegalStateException("Failed to initialize payment order");
        }

        RazorpayOrderResult razorpayOrder;
        try {
            razorpayOrder = razorpayClient.createOrder(
                    amountInSubunits,
                    pkg.getCurrency(),
                    receiptId,
                    Map.of(
                            "userId", String.valueOf(userId),
                            "packageCode", pkg.getCode(),
                            "paymentOrderId", String.valueOf(initiatedOrder.getId())
                    )
            );
        } catch (RuntimeException ex) {
            markOrderCreationFailed(initiatedOrder.getId(), ex.getMessage());
            throw ex;
        }

        PaymentOrderEntity pendingOrder = transactionTemplate.execute(status -> {
            PaymentOrderEntity order = paymentOrderRepository.findByIdForUpdate(initiatedOrder.getId())
                    .orElseThrow(() -> new PaymentOrderNotFoundException(
                            "Payment order not found for id=" + initiatedOrder.getId()
                    ));
            order.setRazorpayOrderId(razorpayOrder.id());
            order.setStatus(PaymentOrderStatus.PENDING);
            return paymentOrderRepository.save(order);
        });

        if (pendingOrder == null) {
            throw new IllegalStateException("Failed to update payment order with Razorpay order id");
        }

        log.info("Created Razorpay order razorpayOrderId={} orderId={} userId={} packageCode={}",
                pendingOrder.getRazorpayOrderId(), pendingOrder.getId(), userId, pkg.getCode());

        return paymentMapper.toCreatePaymentOrderResponse(pendingOrder, amountInSubunits, keyId);
    }

    @Override
    public PaymentOrderResponse verifyPayment(Long userId, VerifyPaymentRequest request) {
        validateUserId(userId);
        if (request == null) {
            throw new IllegalArgumentException("VerifyPaymentRequest must not be null");
        }
        razorpayClient.requireKeySecret();

        String providedOrderId = request.getRazorpayOrderId().trim();
        String providedPaymentId = request.getRazorpayPaymentId().trim();
        String providedSignature = request.getRazorpaySignature().trim();

        return transactionTemplate.execute(status -> {
            PaymentOrderEntity order = paymentOrderRepository
                    .findByRazorpayOrderIdAndUserIdForUpdate(providedOrderId, userId)
                    .orElseThrow(() -> new PaymentOrderNotFoundException(
                            "Payment order not found for razorpayOrderId=" + providedOrderId
                    ));

            // Always verify against the DB-stored order id
            if (!razorpayClient.verifyCheckoutSignature(
                    order.getRazorpayOrderId(),
                    providedPaymentId,
                    providedSignature
            )) {
                throw new InvalidPaymentSignatureException("Invalid Razorpay payment signature");
            }

            if (order.isCreditsIssued() && order.getStatus() == PaymentOrderStatus.SUCCESS) {
                return paymentMapper.toPaymentOrderResponse(order);
            }

            issueCreditsForCapturedOrder(order, providedPaymentId, providedSignature, utcNow());
            return paymentMapper.toPaymentOrderResponse(order);
        });
    }

    @Override
    public PaymentOrderResponse syncPaymentOrder(Long userId, Long orderId) {
        validateUserId(userId);
        validateOrderId(orderId);

        PaymentOrderEntity snapshot = paymentOrderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + orderId));

        if (snapshot.getStatus() == PaymentOrderStatus.SUCCESS && snapshot.isCreditsIssued()) {
            return paymentMapper.toPaymentOrderResponse(snapshot);
        }
        if (isBlank(snapshot.getRazorpayOrderId())) {
            return paymentMapper.toPaymentOrderResponse(snapshot);
        }

        // External HTTP lookup outside DB transaction/lock
        List<RazorpayPaymentResult> payments = razorpayClient.fetchPaymentsForOrder(snapshot.getRazorpayOrderId());
        Optional<RazorpayPaymentResult> capturedOpt = findCapturedPayment(payments);
        Optional<RazorpayPaymentResult> latestFailedOpt = findLatestFailedPayment(payments);

        return transactionTemplate.execute(status -> {
            PaymentOrderEntity order = paymentOrderRepository.findByIdAndUserIdForUpdate(orderId, userId)
                    .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + orderId));

            if (order.getStatus() == PaymentOrderStatus.SUCCESS && order.isCreditsIssued()) {
                return paymentMapper.toPaymentOrderResponse(order);
            }

            if (capturedOpt.isPresent()) {
                RazorpayPaymentResult captured = capturedOpt.get();
                verifyAmountAndCurrencyMatch(order, captured.amount(), captured.currency(), "sync");
                issueCreditsForCapturedOrder(order, captured.id(), null, utcNow());
                return paymentMapper.toPaymentOrderResponse(order);
            }

            if (hasAuthorizedPayment(payments)) {
                log.warn("Razorpay payment is authorized but not yet captured for orderId={} razorpayOrderId={}. "
                                + "Ensure Auto-capture is enabled in Razorpay Dashboard.",
                        order.getId(), order.getRazorpayOrderId());
                return paymentMapper.toPaymentOrderResponse(order);
            }

            if (latestFailedOpt.isPresent() && order.getStatus() == PaymentOrderStatus.PENDING) {
                RazorpayPaymentResult failed = latestFailedOpt.get();
                order.setStatus(PaymentOrderStatus.FAILED);
                if (order.getRazorpayPaymentId() == null) {
                    order.setRazorpayPaymentId(failed.id());
                }
                order.setFailureReason(truncate(
                        failed.errorDescription() != null ? failed.errorDescription() : "Payment failed at Razorpay",
                        500
                ));
                paymentOrderRepository.save(order);
            }

            return paymentMapper.toPaymentOrderResponse(order);
        });
    }

    @Override
    public PaymentOrderResponse cancelPaymentOrder(Long userId, Long orderId) {
        validateUserId(userId);
        validateOrderId(orderId);

        PaymentOrderEntity snapshot = paymentOrderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + orderId));

        if (snapshot.getStatus() == PaymentOrderStatus.CANCELED
                || snapshot.getStatus() == PaymentOrderStatus.FAILED
                || snapshot.getStatus() == PaymentOrderStatus.SUCCESS) {
            return paymentMapper.toPaymentOrderResponse(snapshot);
        }

        // Prevent canceling an order whose payment already succeeded or is mid-capture
        List<RazorpayPaymentResult> payments = isBlank(snapshot.getRazorpayOrderId())
                ? List.of()
                : razorpayClient.fetchPaymentsForOrder(snapshot.getRazorpayOrderId());
        Optional<RazorpayPaymentResult> capturedOpt = findCapturedPayment(payments);
        boolean hasAuthorized = hasAuthorizedPayment(payments);

        return transactionTemplate.execute(status -> {
            PaymentOrderEntity order = paymentOrderRepository.findByIdAndUserIdForUpdate(orderId, userId)
                    .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + orderId));

            if (order.getStatus() == PaymentOrderStatus.SUCCESS && order.isCreditsIssued()) {
                return paymentMapper.toPaymentOrderResponse(order);
            }
            if (capturedOpt.isPresent()) {
                RazorpayPaymentResult captured = capturedOpt.get();
                verifyAmountAndCurrencyMatch(order, captured.amount(), captured.currency(), "cancel-check");
                issueCreditsForCapturedOrder(order, captured.id(), null, utcNow());
                return paymentMapper.toPaymentOrderResponse(order);
            }
            if (hasAuthorized) {
                throw new IllegalStateException(
                        "Payment is authorized and awaiting capture; order cannot be canceled yet."
                );
            }
            if (order.getStatus() == PaymentOrderStatus.INITIATED
                    || order.getStatus() == PaymentOrderStatus.PENDING) {
                order.setStatus(PaymentOrderStatus.CANCELED);
                order.setFailureReason("Canceled by user");
                paymentOrderRepository.save(order);
                log.info("Canceled payment orderId={} userId={}", order.getId(), userId);
            }
            return paymentMapper.toPaymentOrderResponse(order);
        });
    }

    @Override
    public void handleRazorpayWebhook(String rawPayload, String signatureHeader, String eventId) {
        if (!razorpayClient.verifyWebhookSignature(rawPayload, signatureHeader)) {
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

        String dedupKey = buildWebhookDedupKey(eventId);
        if (dedupKey != null && processedEventRepository.existsById(dedupKey)) {
            log.info("Skipping duplicate Razorpay webhook event={} eventId={}", eventType, eventId);
            return;
        }

        JsonNode paymentEntity = root.path("payload").path("payment").path("entity");
        JsonNode orderEntity = root.path("payload").path("order").path("entity");
        JsonNode refundEntity = root.path("payload").path("refund").path("entity");

        switch (eventType) {
            case "payment.captured" -> {
                String razorpayOrderId = readTextOrNull(paymentEntity, "order_id");
                String razorpayPaymentId = readTextOrNull(paymentEntity, "id");
                Long paidSubunits = readLongOrNull(paymentEntity, "amount");
                String paidCurrency = readTextOrNull(paymentEntity, "currency");
                processWebhookCaptured(razorpayOrderId, razorpayPaymentId, paidSubunits, paidCurrency, dedupKey, eventType);
            }
            case "order.paid" -> {
                String paymentStatus = readTextOrNull(paymentEntity, "status");
                String orderStatus = readTextOrNull(orderEntity, "status");
                if (!"captured".equalsIgnoreCase(paymentStatus) && !"paid".equalsIgnoreCase(orderStatus)) {
                    log.info("Ignoring order.paid webhook until captured [paymentStatus={}, orderStatus={}, eventId={}]",
                            paymentStatus, orderStatus, eventId);
                    return;
                }
                String razorpayOrderId = firstNonBlank(
                        readTextOrNull(paymentEntity, "order_id"),
                        readTextOrNull(orderEntity, "id")
                );
                String razorpayPaymentId = readTextOrNull(paymentEntity, "id");
                Long paidSubunits = firstNonNull(
                        readLongOrNull(paymentEntity, "amount"),
                        readLongOrNull(orderEntity, "amount_paid")
                );
                String paidCurrency = firstNonBlank(
                        readTextOrNull(paymentEntity, "currency"),
                        readTextOrNull(orderEntity, "currency")
                );
                processWebhookCaptured(razorpayOrderId, razorpayPaymentId, paidSubunits, paidCurrency, dedupKey, eventType);
            }
            case "payment.authorized" -> {
                String razorpayOrderId = readTextOrNull(paymentEntity, "order_id");
                String razorpayPaymentId = readTextOrNull(paymentEntity, "id");
                log.warn("Received payment.authorized [orderId={}, paymentId={}, eventId={}]. "
                                + "Enable Auto-capture in Razorpay Dashboard so payment.captured fires automatically.",
                        razorpayOrderId, razorpayPaymentId, eventId);
            }
            case "payment.failed" -> {
                String razorpayOrderId = readTextOrNull(paymentEntity, "order_id");
                String razorpayPaymentId = readTextOrNull(paymentEntity, "id");
                String errorDescription = readTextOrNull(paymentEntity, "error_description");
                processWebhookFailed(razorpayOrderId, razorpayPaymentId, errorDescription, dedupKey, eventType);
            }
            case "refund.processed", "payment.refunded" -> {
                String refundId = readTextOrNull(refundEntity, "id");
                String paymentId = firstNonBlank(
                        readTextOrNull(refundEntity, "payment_id"),
                        readTextOrNull(paymentEntity, "id")
                );
                Long refundAmount = firstNonNull(
                        readLongOrNull(refundEntity, "amount"),
                        readLongOrNull(paymentEntity, "amount_refunded")
                );
                log.warn("Received Razorpay refund webhook [event={}, refundId={}, paymentId={}, amountSubunits={}, eventId={}]. "
                                + "Review credit adjustment via ADMIN_ADJUSTMENT / REFUND ledger entry if required.",
                        eventType, refundId, paymentId, refundAmount, eventId);
                recordWebhookEventStandalone(dedupKey, eventType);
            }
            default -> log.info("Ignoring unhandled Razorpay webhook event={} eventId={}", eventType, eventId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentOrderResponse getPaymentOrder(Long userId, Long orderId) {
        validateUserId(userId);
        validateOrderId(orderId);
        PaymentOrderEntity order = paymentOrderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new PaymentOrderNotFoundException("Payment order not found for id=" + orderId));
        return paymentMapper.toPaymentOrderResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentOrderResponse> getPaymentHistory(Long userId, Pageable pageable) {
        validateUserId(userId);
        Page<PaymentOrderEntity> page = paymentOrderRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, pageable);
        return paymentMapper.toPagedPaymentOrderResponse(page);
    }

    @Override
    public int reconcilePendingOrders() {
        if (!razorpayClient.isApiConfigured()) {
            log.debug("Skipping payment reconciliation: Razorpay API keys are not configured");
            return 0;
        }

        LocalDateTime now = utcNow();
        BillingProperties.Razorpay config = billingProperties.getRazorpay();
        LocalDateTime createdBefore = now.minusMinutes(config.getReconciliationMinAgeMinutes());
        LocalDateTime createdAfter = now.minusHours(RECONCILE_LOOKBACK_HOURS);
        LocalDateTime expiryCutoff = now.minusMinutes(config.getOrderExpiryMinutes());

        int updatedCount = 0;

        // 1. Clean up orphaned INITIATED orders where razorpayOrderId was never persisted
        List<Long> orphanIds = paymentOrderRepository.findOrphanedInitiatedOrderIds(
                PaymentOrderStatus.INITIATED,
                now.minusMinutes(ORPHAN_INITIATED_TIMEOUT_MINUTES),
                PageRequest.of(0, RECONCILE_BATCH_SIZE)
        );
        for (Long orphanId : orphanIds) {
            try {
                Boolean updated = transactionTemplate.execute(status -> {
                    Optional<PaymentOrderEntity> orderOpt = paymentOrderRepository.findByIdForUpdate(orphanId);
                    if (orderOpt.isEmpty()) {
                        return false;
                    }
                    PaymentOrderEntity order = orderOpt.get();
                    if (order.getStatus() != PaymentOrderStatus.INITIATED || order.getRazorpayOrderId() != null) {
                        return false;
                    }
                    order.setStatus(PaymentOrderStatus.FAILED);
                    order.setFailureReason("Order initialization timed out before Razorpay order creation");
                    paymentOrderRepository.save(order);
                    return true;
                });
                if (Boolean.TRUE.equals(updated)) {
                    updatedCount++;
                }
            } catch (Exception ex) {
                log.error("Failed to clean up orphaned INITIATED orderId={}: {}", orphanId, ex.getMessage());
            }
        }

        // 2. Reconcile PENDING orders against Razorpay Orders Payments API
        List<PendingOrderView> pendingOrders = paymentOrderRepository.findPendingOrdersForReconciliation(
                PaymentOrderStatus.PENDING,
                createdAfter,
                createdBefore,
                PageRequest.of(0, RECONCILE_BATCH_SIZE)
        );

        for (PendingOrderView pending : pendingOrders) {
            try {
                List<RazorpayPaymentResult> payments =
                        razorpayClient.fetchPaymentsForOrder(pending.getRazorpayOrderId());
                Optional<RazorpayPaymentResult> capturedOpt = findCapturedPayment(payments);
                boolean hasAuthorized = hasAuthorizedPayment(payments);
                Optional<RazorpayPaymentResult> failedOpt = findLatestFailedPayment(payments);
                boolean isExpired = pending.getCreatedAt() != null && pending.getCreatedAt().isBefore(expiryCutoff);

                Boolean updated = transactionTemplate.execute(status -> {
                    Optional<PaymentOrderEntity> orderOpt = paymentOrderRepository.findByIdForUpdate(pending.getId());
                    if (orderOpt.isEmpty()) {
                        return false;
                    }
                    PaymentOrderEntity order = orderOpt.get();
                    if (order.getStatus() != PaymentOrderStatus.PENDING || order.isCreditsIssued()) {
                        return false;
                    }

                    if (capturedOpt.isPresent()) {
                        RazorpayPaymentResult captured = capturedOpt.get();
                        verifyAmountAndCurrencyMatch(order, captured.amount(), captured.currency(), "reconcile");
                        issueCreditsForCapturedOrder(order, captured.id(), null, utcNow());
                        log.info("Reconciled missed capture for orderId={} razorpayOrderId={} paymentId={}",
                                order.getId(), order.getRazorpayOrderId(), captured.id());
                        return true;
                    }

                    if (hasAuthorized) {
                        log.warn("Reconciliation found authorized (uncaptured) payment for orderId={} razorpayOrderId={}",
                                order.getId(), order.getRazorpayOrderId());
                        return false;
                    }

                    if (isExpired) {
                        if (failedOpt.isPresent()) {
                            RazorpayPaymentResult failed = failedOpt.get();
                            order.setStatus(PaymentOrderStatus.FAILED);
                            if (order.getRazorpayPaymentId() == null) {
                                order.setRazorpayPaymentId(failed.id());
                            }
                            order.setFailureReason(truncate(
                                    failed.errorDescription() != null
                                            ? failed.errorDescription()
                                            : "Payment attempt failed and order expired",
                                    500
                            ));
                        } else {
                            order.setStatus(PaymentOrderStatus.CANCELED);
                            order.setFailureReason("Order expired without completed payment");
                        }
                        paymentOrderRepository.save(order);
                        return true;
                    }

                    return false;
                });

                if (Boolean.TRUE.equals(updated)) {
                    updatedCount++;
                }
            } catch (Exception ex) {
                log.error("Failed to reconcile orderId={} razorpayOrderId={}: {}",
                        pending.getId(), pending.getRazorpayOrderId(), ex.getMessage());
            }
        }

        return updatedCount;
    }

    private void processWebhookCaptured(
            String razorpayOrderId,
            String razorpayPaymentId,
            Long paidSubunits,
            String paidCurrency,
            String dedupKey,
            String eventType
    ) {
        if (isBlank(razorpayOrderId) || isBlank(razorpayPaymentId)) {
            log.warn("Webhook {} missing order/payment ID dedupKey={}", eventType, dedupKey);
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            if (dedupKey != null && processedEventRepository.existsById(dedupKey)) {
                return;
            }
            PaymentOrderEntity order = paymentOrderRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                    .orElse(null);
            if (order == null) {
                log.warn("Webhook order not found locally razorpayOrderId={} event={} dedupKey={}",
                        razorpayOrderId, eventType, dedupKey);
                return;
            }
            verifyAmountAndCurrencyMatch(order, paidSubunits, paidCurrency, "webhook:" + eventType);
            issueCreditsForCapturedOrder(order, razorpayPaymentId, null, utcNow());
            recordWebhookEventInCurrentTx(dedupKey, eventType);
        });
    }

    private void processWebhookFailed(
            String razorpayOrderId,
            String razorpayPaymentId,
            String errorDescription,
            String dedupKey,
            String eventType
    ) {
        if (isBlank(razorpayOrderId)) {
            log.warn("Webhook payment.failed missing order_id dedupKey={}", dedupKey);
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            if (dedupKey != null && processedEventRepository.existsById(dedupKey)) {
                return;
            }
            PaymentOrderEntity order = paymentOrderRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                    .orElse(null);
            if (order == null) {
                return;
            }
            // Do not downgrade an already SUCCESS order
            if (order.getStatus() == PaymentOrderStatus.INITIATED || order.getStatus() == PaymentOrderStatus.PENDING) {
                order.setStatus(PaymentOrderStatus.FAILED);
                if (order.getRazorpayPaymentId() == null && !isBlank(razorpayPaymentId)) {
                    order.setRazorpayPaymentId(razorpayPaymentId);
                }
                order.setFailureReason(truncate(errorDescription, 500));
                paymentOrderRepository.save(order);
                log.info("Marked payment order FAILED razorpayOrderId={} dedupKey={}", razorpayOrderId, dedupKey);
            }
            recordWebhookEventInCurrentTx(dedupKey, eventType);
        });
    }

    // Lock ordering: payment_orders -> user_credit_wallets
    private void issueCreditsForCapturedOrder(
            PaymentOrderEntity order,
            String razorpayPaymentId,
            String checkoutSignature,
            LocalDateTime now
    ) {
        String idempotencyKey = "recharge:" + order.getId();
        if (order.isCreditsIssued() || ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
            if (order.getStatus() != PaymentOrderStatus.SUCCESS || !order.isCreditsIssued()) {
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
        paymentOrderRepository.saveAndFlush(order);

        WalletLedgerEntries entry = walletMapper.toLedgerEntry(
                wallet,
                idempotencyKey,
                WalletEntryType.RECHARGE_CREDIT,
                CreditBucket.PURCHASED,
                AiFeatureType.NONE,
                creditsToGrant,
                wallet.getReservedCredits(),
                BillingReferenceType.PAYMENT_ORDER,
                order.getId(),
                null,
                "Purchased " + order.getPackageName() + " (" + creditsToGrant + " credits)",
                now
        );
        ledgerRepository.save(entry);

        log.info("Issued {} purchased credits for orderId={} userId={} paymentId={}",
                creditsToGrant, order.getId(), order.getUserId(), razorpayPaymentId);
    }

    private void verifyAmountAndCurrencyMatch(
            PaymentOrderEntity order,
            Long paidSubunits,
            String paidCurrency,
            String source
    ) {
        if (paidSubunits != null) {
            long expectedSubunits = toSubunits(order.getAmount(), order.getCurrency());
            if (paidSubunits != expectedSubunits) {
                log.error("Amount mismatch [source={}, orderId={}, expected={}, actual={}]",
                        source, order.getId(), expectedSubunits, paidSubunits);
                throw new IllegalStateException("Captured payment amount does not match order amount");
            }
        }
        if (!isBlank(paidCurrency) && !paidCurrency.equalsIgnoreCase(order.getCurrency())) {
            log.error("Currency mismatch [source={}, orderId={}, expected={}, actual={}]",
                    source, order.getId(), order.getCurrency(), paidCurrency);
            throw new IllegalStateException("Captured payment currency does not match order currency");
        }
    }

    private void recordWebhookEventStandalone(String dedupKey, String eventType) {
        if (dedupKey == null) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> recordWebhookEventInCurrentTx(dedupKey, eventType));
    }

    private void recordWebhookEventInCurrentTx(String dedupKey, String eventType) {
        if (dedupKey == null || processedEventRepository.existsById(dedupKey)) {
            return;
        }
        processedEventRepository.saveAndFlush(
                walletMapper.toProcessedEventEntity(dedupKey, "razorpay.webhook." + eventType, utcNow())
        );
    }

    private String buildWebhookDedupKey(String rawEventId) {
        if (isBlank(rawEventId)) {
            return null;
        }
        String candidate = WEBHOOK_EVENT_KEY_PREFIX + rawEventId.trim();
        return candidate.length() <= MAX_EVENT_ID_LENGTH ? candidate : null;
    }

    private Optional<RazorpayPaymentResult> findCapturedPayment(List<RazorpayPaymentResult> payments) {
        return payments.stream()
                .filter(p -> "captured".equalsIgnoreCase(p.status()))
                .findFirst();
    }

    private boolean hasAuthorizedPayment(List<RazorpayPaymentResult> payments) {
        return payments.stream()
                .anyMatch(p -> "authorized".equalsIgnoreCase(p.status()));
    }

    private Optional<RazorpayPaymentResult> findLatestFailedPayment(List<RazorpayPaymentResult> payments) {
        return payments.stream()
                .filter(p -> "failed".equalsIgnoreCase(p.status()))
                .reduce((first, second) -> second);
    }

    private void markOrderCreationFailed(Long orderId, String failureReason) {
        try {
            transactionTemplate.executeWithoutResult(status ->
                    paymentOrderRepository.findById(orderId).ifPresent(order -> {
                        order.setStatus(PaymentOrderStatus.FAILED);
                        order.setFailureReason(truncate(failureReason, 500));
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

    private long toSubunits(BigDecimal amount, String currencyCode) {
        int fractionDigits = Math.max(0, Currency.getInstance(currencyCode).getDefaultFractionDigits());
        return amount.movePointRight(fractionDigits).longValueExact();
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

    private String firstNonBlank(String first, String second) {
        if (!isBlank(first)) {
            return first;
        }
        return !isBlank(second) ? second : null;
    }

    private Long firstNonNull(Long first, Long second) {
        return first != null ? first : second;
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid userId is required");
        }
    }

    private void validateOrderId(Long orderId) {
        if (orderId == null || orderId <= 0) {
            throw new IllegalArgumentException("Valid orderId is required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}