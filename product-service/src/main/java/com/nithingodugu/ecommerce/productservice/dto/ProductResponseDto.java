package com.nithingodugu.ecommerce.productservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProductResponseDto(
        String productId,
        String name,
        String description,
        String image,
        BigDecimal price,
        String category,
        Boolean active,
        LocalDateTime createdAt
) {}
