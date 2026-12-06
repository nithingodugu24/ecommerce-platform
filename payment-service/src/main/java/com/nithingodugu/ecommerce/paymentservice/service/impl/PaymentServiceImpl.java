package com.nithingodugu.ecommerce.paymentservice.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsResponse;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsStatus;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.PaymentAuthorizedEvent;
import com.nithingodugu.ecommerce.common.event.PaymentFailedEvent;
import com.nithingodugu.ecommerce.paymentservice.config.Inbox;
import com.nithingodugu.ecommerce.paymentservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import com.nithingodugu.ecommerce.paymentservice.dto.PaymentCreateResponse;
import com.nithingodugu.ecommerce.paymentservice.exceptions.PaymentNotFoundException;
import com.nithingodugu.ecommerce.paymentservice.exceptions.ProviderRejectedException;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.paymentservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider;
import com.nithingodugu.ecommerce.paymentservice.repository.PaymentRepository;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import io.opentelemetry.api.trace.Span;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository payments;
    private final OrderRemoteClient orderRemoteClient;
    private final OutboxEventRepository outbox;
    private final ObjectMapper mapper;
    private final TransactionLocks locks;
    private final StripeProvider stripe;
    private final Inbox inbox;
    private final TransactionTemplate transactions;

    private record RefundWork(
            String orderId,
            String paymentId,
            String providerReference,
            String refundId,
            int refundAttempt
    ) {}

    @Override
    public PaymentCreateResponse pay(String orderId, String userId) {
        // Fetch authoritative order state outside DB transaction to avoid holding connections over HTTP.
        OrderDetailsResponse details = orderRemoteClient.getOrderDetails(userId, orderId);
        if (details == null || details.status() != OrderDetailsStatus.SUCCESS
                || !"PENDING".equals(details.orderStatus())) {
            throw new IllegalStateException("Order is not payable");
        }

        // Phase 1: create or load PENDING payment row under advisory lock.
        PaymentCreateResponse existingOrPending = transactions.execute(status -> {
            locks.lock("payment:" + orderId);
            Payment payment = payments.findByOrderId(orderId).orElseGet(() -> {
                Payment created = new Payment();
                created.setPaymentId(UUID.nameUUIDFromBytes(orderId.getBytes(StandardCharsets.UTF_8)).toString());
                created.setOrderId(orderId);
                created.setUserId(userId);
                created.setAmount(details.amount());
                created.setStatus(PaymentStatus.PENDING);
                return payments.save(created);
            });

            if (!Objects.equals(payment.getUserId(), userId) || payment.getStatus() != PaymentStatus.PENDING) {
                throw new IllegalStateException("Payment is closed");
            }

            return response(payment);
        });

        if (existingOrPending.gatewayUrl() != null) {
            return existingOrPending;
        }

        // Phase 2: create Stripe Checkout session outside DB transaction using idempotent key.
        JsonNode session = stripe.checkout(
                existingOrPending.paymentId(),
                orderId,
                existingOrPending.amount()
        );
        String sessionId = session.path("id").asText();
        String gatewayUrl = session.path("url").asText();

        // Phase 3: persist provider session & checkout URL.
        return transactions.execute(status -> {
            locks.lock("payment:" + orderId);
            Payment payment = payments.findByOrderId(orderId)
                    .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
            if (payment.getGatewayUrl() == null) {
                payment.setProviderSession(sessionId);
                payment.setGatewayUrl(gatewayUrl);
                payments.save(payment);
            }
            return response(payment);
        });
    }

    @Override
    public void handleProviderWebhook(byte[] rawBody, String signature) {
        JsonNode event = stripe.verify(rawBody, signature);
        String eventId = "stripe:" + event.path("id").asText();

        inbox.consume(eventId, () -> {
            String type = event.path("type").asText();
            JsonNode object = event.path("data").path("object");
            if (!type.startsWith("checkout.session.")) {
                return;
            }

            String paymentId = object.path("client_reference_id").asText();
            String orderId = payments.orderIdForPayment(paymentId)
                    .orElseThrow(() -> new IllegalStateException("Payment not ready"));
            locks.lock("payment:" + orderId);

            Payment payment = payments.findByPaymentId(paymentId)
                    .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));

            if (!Objects.equals(payment.getProviderSession(), object.path("id").asText())) {
                throw new IllegalArgumentException("Wrong payment session");
            }

            boolean success = (type.equals("checkout.session.completed")
                    || type.equals("checkout.session.async_payment_succeeded"))
                    && "paid".equals(object.path("payment_status").asText());

            if (success) {
                long expectedMinorUnits = payment.getAmount().movePointRight(2).longValueExact();
                if (object.path("amount_total").asLong() != expectedMinorUnits
                        || !stripe.getCurrency().equals(object.path("currency").asText())) {
                    throw new IllegalArgumentException("Payment amount or currency mismatch");
                }

                if (payment.getStatus() == PaymentStatus.AUTHORIZED
                        || payment.getStatus() == PaymentStatus.REFUNDED
                        || payment.getStatus() == PaymentStatus.REFUND_PENDING
                        || payment.getStatus() == PaymentStatus.REFUND_FAILED) {
                    return;
                }

                payment.setProviderReference(object.path("payment_intent").asText());
                if (payment.isCancelRequested()) {
                    payment.setStatus(PaymentStatus.REFUND_PENDING);
                    log.info("Late payment received after cancellation, queued for refund",
                            kv("paymentId", paymentId),
                            kv("orderId", orderId));
                } else {
                    payment.setStatus(PaymentStatus.AUTHORIZED);
                    saveOutboxEvent(payment, "payment.authorized", new PaymentAuthorizedEvent(payment.getOrderId()));
                    log.info("Payment authorized", kv("paymentId", paymentId), kv("orderId", orderId));
                }
                payments.save(payment);
            } else if (type.equals("checkout.session.expired")
                    || type.equals("checkout.session.async_payment_failed")) {
                fail(payment, "PROVIDER_FAILED");
            }
        });
    }

    @Override
    @Transactional
    public void processPaymentFailed(Payment detached, String reference, String error) {
        locks.lock("payment:" + detached.getOrderId());
        Payment payment = payments.findByPaymentId(detached.getPaymentId())
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
        fail(payment, error);
    }

    private void fail(Payment payment, String error) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return;
        }
        payment.setStatus(PaymentStatus.FAILED);
        payment.setErrorCode(error);
        payment.setCancelRequested(true);
        payments.save(payment);
        saveOutboxEvent(payment, "payment.failed", new PaymentFailedEvent(payment.getOrderId(), error));
        log.info("Payment marked failed",
                kv("paymentId", payment.getPaymentId()),
                kv("orderId", payment.getOrderId()),
                kv("errorCode", error));
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentCreateResponse getPayment(String paymentId, String userId) {
        Payment payment = payments.findByPaymentId(paymentId)
                .filter(p -> Objects.equals(p.getUserId(), userId))
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
        return response(payment);
    }

    @Override
    @Transactional
    public void processRefund(OrderCancelledEvent cancellation) {
        if (cancellation == null || cancellation.getOrderId() == null || cancellation.getOrderId().isBlank()) {
            throw new IllegalArgumentException("Invalid order cancellation event");
        }
        locks.lock("payment:" + cancellation.getOrderId());
        Payment payment = payments.findByOrderId(cancellation.getOrderId()).orElseGet(() -> {
            Payment tombstone = new Payment();
            tombstone.setPaymentId(
                    UUID.nameUUIDFromBytes(cancellation.getOrderId().getBytes(StandardCharsets.UTF_8)).toString()
            );
            tombstone.setOrderId(cancellation.getOrderId());
            tombstone.setAmount(cancellation.getAmountPaid() == null ? BigDecimal.ZERO : cancellation.getAmountPaid());
            tombstone.setStatus(PaymentStatus.CANCELLED);
            return tombstone;
        });

        payment.setCancelRequested(true);
        if (payment.getStatus() == PaymentStatus.AUTHORIZED) {
            payment.setStatus(PaymentStatus.REFUND_PENDING);
            log.info("Queued refund for cancelled authorized payment",
                    kv("paymentId", payment.getPaymentId()),
                    kv("orderId", payment.getOrderId()));
        } else if (payment.getStatus() == PaymentStatus.PENDING) {
            payment.setStatus(PaymentStatus.CANCELLED);
        }
        payments.save(payment);
    }

    @Override
    public void refundPending(String paymentId) {
        RefundWork work = transactions.execute(status -> {
            String orderId = payments.orderIdForPayment(paymentId)
                    .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
            locks.lock("payment:" + orderId);
            Payment payment = payments.findByPaymentId(paymentId)
                    .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
            if (payment.getStatus() != PaymentStatus.REFUND_PENDING) {
                return null;
            }
            return new RefundWork(
                    orderId,
                    payment.getPaymentId(),
                    payment.getProviderReference(),
                    payment.getRefundId(),
                    payment.getRefundAttempt()
            );
        });

        if (work == null) {
            return;
        }

        if (work.refundId() == null && (work.providerReference() == null || work.providerReference().isBlank())) {
            markRefundFailed(work.orderId(), work.paymentId(), null, "MISSING_PROVIDER_REFERENCE");
            return;
        }

        JsonNode refund;
        try {
            if (work.refundId() == null) {
                String keySuffix = work.refundAttempt() == 0
                        ? work.paymentId()
                        : work.paymentId() + "-retry-" + work.refundAttempt();
                refund = stripe.refund(keySuffix, work.providerReference());
            } else {
                refund = stripe.getRefund(work.refundId());
            }
        } catch (ProviderRejectedException ex) {
            log.error("Stripe permanently rejected refund",
                    kv("paymentId", work.paymentId()),
                    kv("orderId", work.orderId()),
                    kv("error", ex.getMessage()));
            markRefundFailed(work.orderId(), work.paymentId(), work.refundId(), "PROVIDER_REJECTED");
            return;
        }

        String refundId = refund.path("id").asText(work.refundId());
        String refundStatus = refund.path("status").asText();

        transactions.executeWithoutResult(status -> {
            locks.lock("payment:" + work.orderId());
            Payment payment = payments.findByPaymentId(work.paymentId())
                    .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
            if (payment.getStatus() != PaymentStatus.REFUND_PENDING) {
                return;
            }
            payment.setRefundId(refundId);
            switch (refundStatus) {
                case "succeeded" -> {
                    payment.setStatus(PaymentStatus.REFUNDED);
                    payment.setErrorCode(null);
                    log.info("Refund succeeded",
                            kv("paymentId", payment.getPaymentId()),
                            kv("refundId", refundId));
                }
                case "failed", "canceled" -> {
                    payment.setStatus(PaymentStatus.REFUND_FAILED);
                    payment.setErrorCode("PROVIDER_" + refundStatus.toUpperCase());
                    log.warn("Refund failed at provider",
                            kv("paymentId", payment.getPaymentId()),
                            kv("refundId", refundId),
                            kv("providerStatus", refundStatus));
                }
                default -> log.info("Refund still pending at provider",
                        kv("paymentId", payment.getPaymentId()),
                        kv("refundId", refundId),
                        kv("providerStatus", refundStatus));
            }
            payments.save(payment);
        });
    }

    private void markRefundFailed(String orderId, String paymentId, String refundId, String errorCode) {
        transactions.executeWithoutResult(status -> {
            locks.lock("payment:" + orderId);
            Payment payment = payments.findByPaymentId(paymentId).orElse(null);
            if (payment == null || payment.getStatus() != PaymentStatus.REFUND_PENDING) {
                return;
            }
            if (refundId != null) {
                payment.setRefundId(refundId);
            }
            payment.setStatus(PaymentStatus.REFUND_FAILED);
            payment.setErrorCode(errorCode);
            payments.save(payment);
        });
    }

    @Override
    @Transactional
    public void retryFailedRefund(String paymentId) {
        String orderId = payments.orderIdForPayment(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
        locks.lock("payment:" + orderId);
        Payment payment = payments.findByPaymentId(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
        if (payment.getStatus() != PaymentStatus.REFUND_FAILED) {
            throw new IllegalStateException("Refund is not failed");
        }
        payment.setRefundAttempt(payment.getRefundAttempt() + 1);
        payment.setRefundId(null);
        payment.setErrorCode(null);
        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payments.save(payment);
        log.info("Operator queued failed refund for retry",
                kv("paymentId", paymentId),
                kv("attempt", payment.getRefundAttempt()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentCreateResponse> listFailedRefunds() {
        return payments.findTop100ByStatusOrderByUpdatedAtDesc(PaymentStatus.REFUND_FAILED).stream()
                .map(this::response)
                .toList();
    }

    private PaymentCreateResponse response(Payment payment) {
        return new PaymentCreateResponse(
                payment.getOrderId(),
                payment.getPaymentId(),
                payment.getGatewayUrl(),
                payment.getStatus().name(),
                payment.getAmount()
        );
    }

    private void saveOutboxEvent(Payment payment, String topic, Object body) {
        try {
            OutboxEvent event = new OutboxEvent();
            event.setEventId(UUID.randomUUID().toString());
            event.setAggregateType("Payment");
            event.setAggregateId(payment.getOrderId());
            event.setTopic(topic);
            event.setPayload(mapper.writeValueAsString(body));
            event.setStatus(OutboxStatus.PENDING);
            event.setRequestId(MDC.get("requestId"));

            var currentSpan = Span.current().getSpanContext();
            if (currentSpan.isValid()) {
                event.setOriginalTraceId(currentSpan.getTraceId());
                event.setOriginalSpanId(currentSpan.getSpanId());
            }

            outbox.save(event);
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot save payment event", ex);
        }
    }
}
