package com.nithingodugu.ecommerce.orderservice;

import com.nithingodugu.ecommerce.orderservice.config.Inbox;
import com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.orderservice.outbox.publisher.KafkaEventPublisher;
import com.nithingodugu.ecommerce.orderservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.orderservice.scheduler.OutboxWorker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ActiveProfiles("schema-test")
@SpringBootTest(
        classes = SchemaIT.Config.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.sql.init.mode=never",
                "management.tracing.enabled=false"
        }
)
class OutboxRecoveryIT {

    static PostgreSQLContainer<?> database;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("TEST_DATABASE_URL");
        if (url == null) {
            database = new PostgreSQLContainer<>("postgres:16.10");
            database.start();
            url = database.getJdbcUrl();
            registry.add("spring.datasource.username", database::getUsername);
            registry.add("spring.datasource.password", database::getPassword);
        } else {
            url = url.substring(0, url.lastIndexOf('/') + 1) + "order_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    OutboxEventRepository repository;

    @Autowired
    OutboxWorker worker;

    @Autowired
    KafkaEventPublisher publisher;

    @Autowired
    Inbox inbox;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void resetState() {
        jdbc.execute("truncate outbox_events, processed_events restart identity");
        reset(publisher);
    }

    private OutboxEvent savePendingEvent(String eventId) {
        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setAggregateType("Order");
        event.setAggregateId("ORD-1");
        event.setTopic("order.confirmed");
        event.setPayload("{\"orderId\":\"ORD-1\"}");
        event.setStatus(OutboxStatus.PENDING);
        return repository.saveAndFlush(event);
    }

    @Test
    void failedSendRetriesAndPublishesAfterRecovery() {
        OutboxEvent saved = savePendingEvent("evt-recover");

        when(publisher.publish(any(), any(), any(), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka unavailable")))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertTrue(worker.publishNext());
        OutboxEvent afterFailure = repository.findById(saved.getId()).orElseThrow();
        assertEquals(OutboxStatus.PENDING, afterFailure.getStatus());
        assertEquals(1, afterFailure.getRetryCount());
        assertNotNull(afterFailure.getNextAttemptAt());

        // Fast-forward backoff window and recover
        jdbc.update("update outbox_events set next_attempt_at = now() - interval '1 second' where id = ?", saved.getId());
        assertTrue(worker.publishNext());

        OutboxEvent afterRecovery = repository.findById(saved.getId()).orElseThrow();
        assertEquals(OutboxStatus.PROCESSED, afterRecovery.getStatus());
        assertNotNull(afterRecovery.getProcessedAt());
    }

    @Test
    void leasePreventsDuplicateConcurrentClaimAndReclaimsAfterSimulatedCrash() throws Exception {
        OutboxEvent saved = savePendingEvent("evt-lease");

        CountDownLatch inFlight = new CountDownLatch(1);
        CountDownLatch releaseSend = new CountDownLatch(1);
        when(publisher.publish(any(), any(), any(), any(), any())).thenAnswer(inv -> {
            inFlight.countDown();
            releaseSend.await(5, TimeUnit.SECONDS);
            return CompletableFuture.completedFuture(null);
        });

        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Boolean> worker1 = pool.submit(worker::publishNext);
        assertTrue(inFlight.await(5, TimeUnit.SECONDS));

        // While worker 1 holds lease (PROCESSING + future next_attempt_at), worker 2 skips it
        assertFalse(worker.publishNext());
        OutboxEvent leased = repository.findById(saved.getId()).orElseThrow();
        assertEquals(OutboxStatus.PROCESSING, leased.getStatus());

        releaseSend.countDown();
        assertTrue(worker1.get(5, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(OutboxStatus.PROCESSED, repository.findById(saved.getId()).orElseThrow().getStatus());

        // Simulate a crashed worker leaving a PROCESSING row with an expired lease -> next worker reclaims it
        OutboxEvent crashed = savePendingEvent("evt-crashed");
        crashed.setStatus(OutboxStatus.PROCESSING);
        crashed.setNextAttemptAt(Instant.now().minusSeconds(5));
        repository.saveAndFlush(crashed);

        reset(publisher);
        when(publisher.publish(any(), any(), any(), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertTrue(worker.publishNext());
        assertEquals(OutboxStatus.PROCESSED, repository.findById(crashed.getId()).orElseThrow().getStatus());
    }

    @Test
    void inboxRollsBackFailedHandlerAndDeduplicatesCommittedEvent() {
        assertThrows(RuntimeException.class, () -> inbox.consume("evt-inbox", () -> {
            throw new RuntimeException("transient failure");
        }));

        AtomicInteger runs = new AtomicInteger();
        inbox.consume("evt-inbox", runs::incrementAndGet);
        inbox.consume("evt-inbox", runs::incrementAndGet);
        assertEquals(1, runs.get());
    }
}
