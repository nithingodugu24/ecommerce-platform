package com.nithingodugu.ecommerce.cartservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AddToCartRequest(
        @NotEmpty(message = "Items cannot be empty")
        @Size(max = 100, message = "Too many items in request")
        List<@Valid CartItemRequest> items
) {}
