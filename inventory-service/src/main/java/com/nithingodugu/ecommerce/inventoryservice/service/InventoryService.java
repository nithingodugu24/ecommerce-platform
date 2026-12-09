package com.nithingodugu.ecommerce.inventoryservice.service;

import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationRequest;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResponse;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import com.nithingodugu.ecommerce.common.event.ProductDeletedEvent;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.InventoryStatus;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventoryResponseDto;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventorySummaryResponseDto;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventoryUpdateRequestDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface InventoryService {

    void confirm(String orderId);

    InventoryReservationResponse reservation(InventoryReservationRequest request);

    void handleProductCreated(ProductCreatedEvent event);

    void handleProductDeleted(ProductDeletedEvent event);

    InventoryResponseDto getInventory(String productId);

    Page<InventoryResponseDto> getAllInventory(
            String search,
            InventoryStatus status,
            boolean lowStockOnly,
            int lowStockThreshold,
            Pageable pageable
    );

    InventorySummaryResponseDto getInventorySummary(int lowStockThreshold);

    InventoryResponseDto updateInventory(String productId, InventoryUpdateRequestDto request);

    void processOrderCancelled(OrderCancelledEvent event);

    void expireReservation(String orderId);
}
