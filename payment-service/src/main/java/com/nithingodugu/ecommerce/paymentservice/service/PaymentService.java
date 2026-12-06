package com.nithingodugu.ecommerce.paymentservice.service;

import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.dto.PaymentCreateResponse;

import java.util.List;

public interface PaymentService {

    PaymentCreateResponse pay(String orderId, String userId);

    void handleProviderWebhook(byte[] rawBody, String signature);

    default void handleProviderWebhook(String body, String signature) {
        handleProviderWebhook(
                body == null ? null : body.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                signature
        );
    }

    PaymentCreateResponse getPayment(String paymentId, String userId);

    void processRefund(OrderCancelledEvent event);

    void processPaymentFailed(Payment payment, String reference, String errorCode);

    void refundPending(String paymentId);

    void retryFailedRefund(String paymentId);

    List<PaymentCreateResponse> listFailedRefunds();
}
