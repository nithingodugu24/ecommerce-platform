package com.nithingodugu.ecommerce.orderservice.dto;

public record OrderItemResponse(
        String productId,
        String productName,
        java.math.BigDecimal price,
        Integer quantity
) {}
