package com.nithingodugu.ecommerce.productservice.dto;

import java.time.LocalDateTime;

public record ProductResponseDto(
        String productId,
        String name,
        @jakarta.validation.constraints.Size(max=255) String description,
        @jakarta.validation.constraints.Size(max=2048) String image,
        java.math.BigDecimal price,
        String category,
        Boolean active,
        LocalDateTime createdAt
) {
}
