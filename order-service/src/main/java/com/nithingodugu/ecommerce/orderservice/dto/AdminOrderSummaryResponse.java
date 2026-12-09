package com.nithingodugu.ecommerce.orderservice.dto;

import java.math.BigDecimal;

public record AdminOrderSummaryResponse(
        long totalOrders,
        long createdCount,
        long pendingCount,
        long confirmedCount,
        long cancelledCount,
        long failedCount,
        BigDecimal confirmedRevenue
) {
}
