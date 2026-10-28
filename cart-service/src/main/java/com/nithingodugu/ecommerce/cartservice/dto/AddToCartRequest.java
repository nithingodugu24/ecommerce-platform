package com.nithingodugu.ecommerce.cartservice.dto;

import java.util.List;

public record AddToCartRequest(
    @jakarta.validation.constraints.NotEmpty @jakarta.validation.constraints.Size(max=100) List<@jakarta.validation.Valid CartItemRequest> items
) {
}
