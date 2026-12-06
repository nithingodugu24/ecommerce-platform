package com.nithingodugu.ecommerce.paymentservice;

import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.paymentservice.outbox.publisher.KafkaEventPublisher;
import com.nithingodugu.ecommerce.paymentservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.paymentservice.scheduler.OutboxWorker;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OutboxWorkerTest {

    private TransactionTemplate directTransactions() {
        return new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        };
    }

    @Test
    void failedSendRemainsRetryable() {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        KafkaEventPublisher publisher = mock(KafkaEventPublisher.class);
        OutboxEvent event = new OutboxEvent();
        event.setId(1L);
        event.setEventId("stable-id");
        event.setAggregateId("order-1");
        event.setPayload("body");
        event.setTopic("payment.authorized");

        when(repository.claimNext()).thenReturn(Optional.of(event));
        when(repository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findById(1L)).thenReturn(Optional.of(event));
        when(publisher.publish("payment.authorized", "order-1", "body", null, "stable-id"))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka stopped")));

        assertTrue(new OutboxWorker(repository, publisher, directTransactions()).publishNext());
        assertEquals(OutboxStatus.PENDING, event.getStatus());
        assertEquals(1, event.getRetryCount());
        assertNotNull(event.getNextAttemptAt());
    }

    @Test
    void exhaustedSendRequiresReplay() {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        KafkaEventPublisher publisher = mock(KafkaEventPublisher.class);
        OutboxEvent event = new OutboxEvent();
        event.setId(2L);
        event.setRetryCount(4);

        when(repository.claimNext()).thenReturn(Optional.of(event));
        when(repository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findById(2L)).thenReturn(Optional.of(event));
        when(publisher.publish(null, null, null, null, null))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Broker unavailable")));

        new OutboxWorker(repository, publisher, directTransactions()).publishNext();
        assertEquals(OutboxStatus.FAILED, event.getStatus());
        assertEquals(5, event.getRetryCount());
    }
}
