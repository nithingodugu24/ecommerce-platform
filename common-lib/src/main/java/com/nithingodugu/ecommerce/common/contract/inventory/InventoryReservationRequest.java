package com.nithingodugu.ecommerce.common.contract.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record InventoryReservationRequest(
        @NotBlank(message = "Order ID is required")
        String orderId,

        @NotEmpty(message = "Reservation items cannot be empty")
        @Size(max = 100, message = "Too many items in reservation request")
        List<@Valid InventoryReservationItem> items
) {}
