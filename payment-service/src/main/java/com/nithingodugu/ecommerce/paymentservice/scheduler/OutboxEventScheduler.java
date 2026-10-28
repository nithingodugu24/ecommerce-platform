package com.nithingodugu.ecommerce.paymentservice.scheduler;
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="app.scheduling.enabled",havingValue="true",matchIfMissing=true)
@org.springframework.stereotype.Component
@lombok.RequiredArgsConstructor
public class OutboxEventScheduler {
 private final OutboxWorker worker;
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=1000)
 public void publishOutboxEvents() { for(int i=0;i<100 && worker.publishNext();i++) { } }
}
