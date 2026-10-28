package com.nithingodugu.ecommerce.paymentservice.kafka;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
@org.springframework.stereotype.Service
@lombok.RequiredArgsConstructor
public class OrderEventListener {
 private final PaymentService service;
 private final com.fasterxml.jackson.databind.ObjectMapper mapper;
 private final com.nithingodugu.ecommerce.paymentservice.config.Inbox inbox;
 @org.springframework.kafka.annotation.KafkaListener(topics={"order.cancelled"})
 public void cancelled(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,OrderCancelledEvent.class); service.processRefund(event); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
}
