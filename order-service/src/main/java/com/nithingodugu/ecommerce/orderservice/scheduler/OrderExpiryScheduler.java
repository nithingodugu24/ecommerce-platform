package com.nithingodugu.ecommerce.orderservice.scheduler;
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="app.scheduling.enabled",havingValue="true",matchIfMissing=true)
@org.springframework.stereotype.Component
@lombok.RequiredArgsConstructor
public class OrderExpiryScheduler {
 private final com.nithingodugu.ecommerce.orderservice.repository.OrderRepository repository;
 private final com.nithingodugu.ecommerce.orderservice.service.OrderService service;
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=60000)
 public void expire(){
  for(var state:java.util.List.of(com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus.CREATED,com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus.PENDING))
   for(var order:repository.findByOrderStatusAndCreatedAtBefore(state,java.time.Instant.now().minusSeconds(1800)))
    service.processPaymentFailedOrder(order.getOrderId());
 }
}
