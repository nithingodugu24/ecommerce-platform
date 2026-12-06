package com.nithingodugu.ecommerce.common.contract.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ProductsPricingRequest(
        @NotEmpty(message = "Items cannot be empty")
        @Size(max = 100, message = "Too many items in request")
        List<@Valid ProductPricingItem> items
) {}
