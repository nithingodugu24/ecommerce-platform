package com.nithingodugu.ecommerce.orderservice.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.event.PaymentAuthorizedEvent;
import com.nithingodugu.ecommerce.common.event.PaymentFailedEvent;
import com.nithingodugu.ecommerce.orderservice.config.Inbox;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentEventListener {

    private final OrderService service;
    private final ObjectMapper mapper;
    private final Inbox inbox;

    @KafkaListener(topics = {"payment.authorized"})
    public void authorized(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                PaymentAuthorizedEvent event = mapper.readValue(payload, PaymentAuthorizedEvent.class);
                service.processPaymentSuccessOrder(event.orderId());
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid payment authorized event payload", ex);
            }
        });
    }

    @KafkaListener(topics = {"payment.failed"})
    public void failed(String payload, @Header(value = "eventId", required = false) String eventId) {
        inbox.consume(eventId, () -> {
            try {
                PaymentFailedEvent event = mapper.readValue(payload, PaymentFailedEvent.class);
                service.processPaymentFailedOrder(event.orderId());
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid payment failed event payload", ex);
            }
        });
    }
}
