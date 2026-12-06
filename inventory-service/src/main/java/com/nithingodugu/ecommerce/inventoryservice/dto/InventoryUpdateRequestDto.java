package com.nithingodugu.ecommerce.inventoryservice.dto;

public record InventoryUpdateRequestDto(
        @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Integer availableQuantity
) {
}
