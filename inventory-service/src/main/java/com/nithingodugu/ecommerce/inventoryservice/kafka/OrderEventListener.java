package com.nithingodugu.ecommerce.inventoryservice.kafka;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
@org.springframework.stereotype.Service
@lombok.RequiredArgsConstructor
public class OrderEventListener {
 private final InventoryService service;
 private final com.fasterxml.jackson.databind.ObjectMapper mapper;
 private final com.nithingodugu.ecommerce.inventoryservice.config.Inbox inbox;
 @org.springframework.kafka.annotation.KafkaListener(topics={"order.cancelled","order.failed"})
 public void cancelled(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,OrderCancelledEvent.class); service.processOrderCancelled(event); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
 @org.springframework.kafka.annotation.KafkaListener(topics={"order.confirmed"})
 public void confirmed(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,OrderConfirmedEvent.class); service.confirm(event.orderId()); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
}
