package com.nithingodugu.ecommerce.orderservice.kafka;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
@org.springframework.stereotype.Service
@lombok.RequiredArgsConstructor
public class PaymentEventListener {
 private final OrderService service;
 private final com.fasterxml.jackson.databind.ObjectMapper mapper;
 private final com.nithingodugu.ecommerce.orderservice.config.Inbox inbox;
 @org.springframework.kafka.annotation.KafkaListener(topics={"payment.authorized"})
 public void authorized(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,PaymentAuthorizedEvent.class); service.processPaymentSuccessOrder(event.orderId()); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
 @org.springframework.kafka.annotation.KafkaListener(topics={"payment.failed"})
 public void failed(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,PaymentFailedEvent.class); service.processPaymentFailedOrder(event.orderId()); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
}
