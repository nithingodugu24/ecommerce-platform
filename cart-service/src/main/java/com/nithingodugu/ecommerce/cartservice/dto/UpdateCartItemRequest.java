package com.nithingodugu.ecommerce.cartservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdateCartItemRequest(
        @Min(value = 0, message = "Quantity cannot be negative")
        @Max(value = 10000, message = "Quantity cannot exceed 10000")
        int quantity
) {}
