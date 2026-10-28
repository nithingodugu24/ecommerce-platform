package com.nithingodugu.ecommerce.cartservice.dto;

public record CartItemRequest(
        @jakarta.validation.constraints.NotBlank String productId,
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(10000) int quantity
) {
}
