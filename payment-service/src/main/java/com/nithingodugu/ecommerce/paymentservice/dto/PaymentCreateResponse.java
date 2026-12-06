package com.nithingodugu.ecommerce.paymentservice.dto;

import java.math.BigDecimal;

public record PaymentCreateResponse(
        String orderId,
        String paymentId,
        String gatewayUrl,
        String status,
        BigDecimal amount
) {}
