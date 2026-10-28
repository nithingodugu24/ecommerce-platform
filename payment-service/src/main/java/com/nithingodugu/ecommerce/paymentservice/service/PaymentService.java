package com.nithingodugu.ecommerce.paymentservice.service;

import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.dto.PaymentCreateResponse;
import com.nithingodugu.ecommerce.paymentservice.dto.PaymentWebhookRequest;

public interface PaymentService {

//    PaymentServicePaymentResponse authorize(AuthorizePaymentRequest request);

    PaymentCreateResponse pay(String orderNumber, String userId);

    void handleProviderWebhook(String body, String signature);

    PaymentCreateResponse getPayment(String paymentId, String userId);

    void processRefund(OrderCancelledEvent event);

    void processPaymentFailed(Payment payment, String reference, String errorCode);
}
