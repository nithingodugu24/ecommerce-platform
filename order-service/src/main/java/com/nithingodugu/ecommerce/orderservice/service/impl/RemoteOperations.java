package com.nithingodugu.ecommerce.orderservice.service.impl;

import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationRequest;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResponse;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResult;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import com.nithingodugu.ecommerce.orderservice.client.InventoryClient;
import com.nithingodugu.ecommerce.orderservice.client.ProductClient;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@RequiredArgsConstructor
@Slf4j
public class RemoteOperations {

    private final ProductClient productClient;
    private final InventoryClient inventoryClient;

    @CircuitBreaker(name = "productService", fallbackMethod = "productFallback")
    public ProductsPricingResponse getPricing(ProductsPricingRequest request) {
        return productClient.quote(request);
    }

    public ProductsPricingResponse productFallback(ProductsPricingRequest request, Exception ex) {
        if (ex instanceof FeignException.BadRequest) {
            return new ProductsPricingResponse(
                    ProductsPricingStatus.INVALID_PRODUCT,
                    "Invalid products in request",
                    List.of(),
                    null
            );
        }
        log.error("Product service failed", kv("error", ex.getMessage()), ex);
        return new ProductsPricingResponse(
                ProductsPricingStatus.FAILED,
                "Product service unavailable",
                List.of(),
                null
        );
    }

    @CircuitBreaker(name = "inventoryService", fallbackMethod = "inventoryFallback")
    public InventoryReservationResponse reserveInventory(InventoryReservationRequest request) {
        return inventoryClient.reservation(request);
    }

    public InventoryReservationResponse inventoryFallback(InventoryReservationRequest request, Exception ex) {
        if (ex instanceof FeignException.Conflict) {
            return new InventoryReservationResponse(
                    InventoryReservationResult.OUT_OF_STOCK,
                    "One or more items are out of stock"
            );
        }
        if (ex instanceof FeignException.BadRequest) {
            throw new IllegalArgumentException("Invalid inventory reservation request");
        }
        log.error("Inventory service failed", kv("error", ex.getMessage()), ex);
        return new InventoryReservationResponse(
                InventoryReservationResult.FAILED,
                "Inventory service unavailable"
        );
    }
}
