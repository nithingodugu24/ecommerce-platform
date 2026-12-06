package com.nithingodugu.ecommerce.paymentservice.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.paymentservice.config.Inbox;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderEventListener {

    private final PaymentService service;
    private final ObjectMapper mapper;
    private final Inbox inbox;

    @KafkaListener(topics = {"order.cancelled", "order.failed"})
    public void cancelled(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                OrderCancelledEvent event = mapper.readValue(payload, OrderCancelledEvent.class);
                service.processRefund(event);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid order cancelled event payload", ex);
            }
        });
    }
}
