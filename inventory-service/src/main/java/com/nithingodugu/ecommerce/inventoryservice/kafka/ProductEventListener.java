package com.nithingodugu.ecommerce.inventoryservice.kafka;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
@org.springframework.stereotype.Service
@lombok.RequiredArgsConstructor
public class ProductEventListener {
 private final InventoryService service;
 private final com.fasterxml.jackson.databind.ObjectMapper mapper;
 private final com.nithingodugu.ecommerce.inventoryservice.config.Inbox inbox;
 @org.springframework.kafka.annotation.KafkaListener(topics={"product.created"})
 public void created(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,ProductCreatedEvent.class); service.handleProductCreated(event); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
 @org.springframework.kafka.annotation.KafkaListener(topics={"product.deleted"})
 public void deleted(String payload,@org.springframework.messaging.handler.annotation.Header("eventId") String id) {
  inbox.consume(id,()->{ try { var event=mapper.readValue(payload,ProductDeletedEvent.class); service.handleProductDeleted(event); }
    catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid event",ex); }});
 }
}
