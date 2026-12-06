package com.nithingodugu.ecommerce.inventoryservice.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import com.nithingodugu.ecommerce.common.event.ProductDeletedEvent;
import com.nithingodugu.ecommerce.inventoryservice.config.Inbox;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProductEventListener {

    private final InventoryService service;
    private final ObjectMapper mapper;
    private final Inbox inbox;

    @KafkaListener(topics = {"product.created"})
    public void created(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                ProductCreatedEvent event = mapper.readValue(payload, ProductCreatedEvent.class);
                service.handleProductCreated(event);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid product created event payload", ex);
            }
        });
    }

    @KafkaListener(topics = {"product.deleted"})
    public void deleted(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                ProductDeletedEvent event = mapper.readValue(payload, ProductDeletedEvent.class);
                service.handleProductDeleted(event);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid product deleted event payload", ex);
            }
        });
    }
}
