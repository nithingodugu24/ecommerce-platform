package com.nithingodugu.ecommerce.inventoryservice.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.OrderConfirmedEvent;
import com.nithingodugu.ecommerce.inventoryservice.config.Inbox;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderEventListener {

    private final InventoryService service;
    private final ObjectMapper mapper;
    private final Inbox inbox;

    @KafkaListener(topics = {"order.cancelled", "order.failed"})
    public void cancelled(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                OrderCancelledEvent event = mapper.readValue(payload, OrderCancelledEvent.class);
                service.processOrderCancelled(event);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid order cancelled event payload", ex);
            }
        });
    }

    @KafkaListener(topics = {"order.confirmed"})
    public void confirmed(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                OrderConfirmedEvent event = mapper.readValue(payload, OrderConfirmedEvent.class);
                service.confirm(event.orderId());
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid order confirmed event payload", ex);
            }
        });
    }
}
