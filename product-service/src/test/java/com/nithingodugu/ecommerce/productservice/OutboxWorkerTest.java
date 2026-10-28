package com.nithingodugu.ecommerce.productservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.nithingodugu.ecommerce.productservice.scheduler.OutboxWorker;
import com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.productservice.outbox.publisher.KafkaEventPublisher;
import com.nithingodugu.ecommerce.productservice.outbox.entity.*;
class OutboxWorkerTest {
 @Test void failedSendRemainsRetryable() {
  var repository=mock(OutboxEventRepository.class);var publisher=mock(KafkaEventPublisher.class);
  var event=new OutboxEvent();event.setEventId("stable-id");event.setAggregateId("order");event.setPayload("body");event.setTopic("topic");
  when(repository.claimNext()).thenReturn(java.util.Optional.of(event));
  when(publisher.publish("topic","order","body",null,"stable-id")).thenReturn(java.util.concurrent.CompletableFuture.failedFuture(new RuntimeException("Kafka stopped")));
  assertTrue(new OutboxWorker(repository,publisher).publishNext());
  assertEquals(OutboxStatus.PENDING,event.getStatus());assertEquals(1,event.getRetryCount());assertNotNull(event.getNextAttemptAt());
 }
 @Test void exhaustedSendRequiresReplay() {
  var repository=mock(OutboxEventRepository.class);var publisher=mock(KafkaEventPublisher.class);var event=new OutboxEvent();event.setRetryCount(4);
  when(repository.claimNext()).thenReturn(java.util.Optional.of(event));
  when(publisher.publish(null,null,null,null,null)).thenReturn(java.util.concurrent.CompletableFuture.failedFuture(new RuntimeException()));
  new OutboxWorker(repository,publisher).publishNext();assertEquals(OutboxStatus.FAILED,event.getStatus());
 }
}
