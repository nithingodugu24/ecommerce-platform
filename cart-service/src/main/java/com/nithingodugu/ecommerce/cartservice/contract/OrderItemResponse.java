package com.nithingodugu.ecommerce.cartservice.contract;

public record OrderItemResponse(
        String productId,
        String productName,
        java.math.BigDecimal price,
        Integer quantity
) {}
