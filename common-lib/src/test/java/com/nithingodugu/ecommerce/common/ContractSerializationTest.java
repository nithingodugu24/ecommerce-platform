package com.nithingodugu.ecommerce.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationItem;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.dto.ApiError;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.OrderConfirmedEvent;
import com.nithingodugu.ecommerce.common.event.OrderItemEvent;
import com.nithingodugu.ecommerce.common.event.PaymentAuthorizedEvent;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContractSerializationTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void eventsRoundTripCleanlyThroughJson() throws Exception {
        OrderCancelledEvent cancelled = new OrderCancelledEvent();
        cancelled.setOrderId("ORD-123");
        cancelled.setAmountPaid(new BigDecimal("1999.50"));
        cancelled.setItems(List.of(new OrderItemEvent("PRD-1", 2)));

        OrderCancelledEvent decodedCancel = mapper.readValue(
                mapper.writeValueAsString(cancelled),
                OrderCancelledEvent.class
        );
        assertEquals("ORD-123", decodedCancel.getOrderId());
        assertEquals(new BigDecimal("1999.50"), decodedCancel.getAmountPaid());
        assertEquals(1, decodedCancel.getItems().size());

        OrderConfirmedEvent confirmed = mapper.readValue(
                mapper.writeValueAsString(new OrderConfirmedEvent("ORD-123")),
                OrderConfirmedEvent.class
        );
        assertEquals("ORD-123", confirmed.orderId());

        PaymentAuthorizedEvent authorized = mapper.readValue(
                mapper.writeValueAsString(new PaymentAuthorizedEvent("ORD-123")),
                PaymentAuthorizedEvent.class
        );
        assertEquals("ORD-123", authorized.orderId());

        ProductCreatedEvent created = mapper.readValue(
                mapper.writeValueAsString(new ProductCreatedEvent("PRD-1", "Headphones", 20)),
                ProductCreatedEvent.class
        );
        assertEquals("PRD-1", created.getProductId());
        assertEquals(20, created.getInitialQuantity());
    }

    @Test
    void apiErrorSerializesAndDeserializesWithFieldErrors() throws Exception {
        ApiError original = ApiError.builder()
                .status(400)
                .message("Validation failed")
                .errors(List.of(new ApiError.FieldError("price", "must be positive", -5)))
                .timestamp(Instant.parse("2026-10-28T10:00:00Z"))
                .build();

        ApiError decoded = mapper.readValue(mapper.writeValueAsString(original), ApiError.class);
        assertEquals(400, decoded.getStatus());
        assertEquals("Validation failed", decoded.getMessage());
        assertEquals(1, decoded.getErrors().size());
        assertEquals("price", decoded.getErrors().get(0).field());
    }

    @Test
    void sharedRequestsEnforceValidationBounds() {
        ProductsPricingRequest invalidPricing = new ProductsPricingRequest(
                List.of(new ProductPricingItem("", 0))
        );
        assertFalse(validator.validate(invalidPricing).isEmpty());

        InventoryReservationRequest invalidReservation = new InventoryReservationRequest(
                " ",
                List.of(new InventoryReservationItem("PRD-1", 20000))
        );
        assertFalse(validator.validate(invalidReservation).isEmpty());

        InventoryReservationRequest validReservation = new InventoryReservationRequest(
                "ORD-1",
                List.of(new InventoryReservationItem("PRD-1", 3))
        );
        assertTrue(validator.validate(validReservation).isEmpty());
    }
}
