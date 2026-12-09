package com.nithingodugu.ecommerce.inventoryservice.dto;

public record InventorySummaryResponseDto(
        long totalSkus,
        long activeSkus,
        long inactiveSkus,
        long outOfStockCount,
        long lowStockCount,
        long totalAvailableUnits,
        long totalReservedUnits
) {
}
