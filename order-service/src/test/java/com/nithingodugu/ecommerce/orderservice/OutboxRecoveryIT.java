package com.nithingodugu.ecommerce.orderservice;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@org.springframework.test.context.ActiveProfiles("schema-test")
@org.springframework.boot.test.context.SpringBootTest(classes=SchemaIT.Config.class,webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","management.tracing.enabled=false"})
class OutboxRecoveryIT {
 @org.springframework.test.context.DynamicPropertySource static void database(org.springframework.test.context.DynamicPropertyRegistry r){SchemaIT.database(r);}
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.orderservice.outbox.repository.OutboxEventRepository repository;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.orderservice.outbox.publisher.KafkaEventPublisher publisher;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.orderservice.scheduler.OutboxWorker worker;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.orderservice.config.Inbox inbox;
 @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @org.springframework.beans.factory.annotation.Autowired javax.sql.DataSource datasource;
 @BeforeEach void clean(){jdbc.execute("truncate outbox_events,processed_events restart identity");reset(publisher);}
 com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxEvent pending(){var e=new com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxEvent();e.setEventId("event-1");e.setAggregateId("order-1");e.setTopic("order.created");e.setPayload("{}");e.setStatus(com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxStatus.PENDING);return repository.saveAndFlush(e);}
 @Test void failedPublicationRecoversUsingTheSameEventId(){
  var event=pending();when(publisher.publish("order.created","order-1","{}",null,"event-1")).thenReturn(java.util.concurrent.CompletableFuture.failedFuture(new RuntimeException("offline")));
  assertTrue(worker.publishNext());assertEquals("PENDING",repository.findById(event.getId()).orElseThrow().getStatus().name());
  jdbc.update("update outbox_events set next_attempt_at=null");when(publisher.publish("order.created","order-1","{}",null,"event-1")).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
  assertTrue(worker.publishNext());assertEquals("PROCESSED",repository.findById(event.getId()).orElseThrow().getStatus().name());
  verify(publisher,times(2)).publish("order.created","order-1","{}",null,"event-1");
 }
 @Test void abandonedDatabaseClaimIsRecoverable() throws Exception {
  pending();when(publisher.publish(any(),any(),any(),any(),any())).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
  try(var connection=datasource.getConnection()){
   connection.setAutoCommit(false);try(var statement=connection.createStatement()){statement.executeQuery("select id from outbox_events for update").close();}
   assertFalse(worker.publishNext());connection.rollback();
  }
  assertTrue(worker.publishNext());
 }
 @Test void inboxRollsBackWithBusinessChangesAndDeduplicates(){
  assertThrows(IllegalStateException.class,()->inbox.consume("message",()->{pending();throw new IllegalStateException("failed transaction");}));
  assertEquals(0,repository.count());assertEquals(0,jdbc.queryForObject("select count(*) from processed_events",Integer.class));
  var count=new java.util.concurrent.atomic.AtomicInteger();inbox.consume("message",count::incrementAndGet);inbox.consume("message",count::incrementAndGet);assertEquals(1,count.get());
 }
}
