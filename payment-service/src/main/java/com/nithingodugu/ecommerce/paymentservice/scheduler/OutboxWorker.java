package com.nithingodugu.ecommerce.paymentservice.scheduler;

import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.paymentservice.outbox.publisher.KafkaEventPublisher;
import com.nithingodugu.ecommerce.paymentservice.outbox.repository.OutboxEventRepository;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanBuilder;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxWorker {

    private static final int MAX_ATTEMPTS = 5;
    private static final long LEASE_SECONDS = 60L;
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final OutboxEventRepository repository;
    private final KafkaEventPublisher publisher;
    private final TransactionTemplate transactions;

    public boolean publishNext() {
        OutboxEvent claimed = claimNextWithLease();
        if (claimed == null) {
            return false;
        }

        SpanBuilder builder = GlobalOpenTelemetry.get()
                .getTracer("outbox")
                .spanBuilder("outbox.publish");
        if (claimed.getOriginalTraceId() != null && claimed.getOriginalSpanId() != null) {
            builder.addLink(SpanContext.createFromRemoteParent(
                    claimed.getOriginalTraceId(),
                    claimed.getOriginalSpanId(),
                    TraceFlags.getSampled(),
                    TraceState.getDefault()
            ));
        }

        Span span = builder.startSpan();
        try (Scope scope = span.makeCurrent()) {
            publisher.publish(
                    claimed.getTopic(),
                    claimed.getAggregateId(),
                    claimed.getPayload(),
                    claimed.getRequestId(),
                    claimed.getEventId()
            ).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            markProcessed(claimed);
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            markFailedOrRetry(claimed, ex);
        } finally {
            span.end();
        }

        return true;
    }

    private OutboxEvent claimNextWithLease() {
        return transactions.execute(status -> {
            Optional<OutboxEvent> candidate = repository.claimNext();
            if (candidate.isEmpty()) {
                return null;
            }
            OutboxEvent event = candidate.get();
            event.setStatus(OutboxStatus.PROCESSING);
            event.setNextAttemptAt(Instant.now().plusSeconds(LEASE_SECONDS));
            return repository.save(event);
        });
    }

    private void markProcessed(OutboxEvent claimed) {
        transactions.executeWithoutResult(status -> {
            OutboxEvent event = repository.findById(claimed.getId()).orElse(claimed);
            event.setStatus(OutboxStatus.PROCESSED);
            event.setProcessedAt(Instant.now());
            event.setNextAttemptAt(null);
            repository.save(event);
        });
    }

    private void markFailedOrRetry(OutboxEvent claimed, Exception ex) {
        transactions.executeWithoutResult(status -> {
            OutboxEvent event = repository.findById(claimed.getId()).orElse(claimed);
            int attempts = event.getRetryCount() + 1;
            event.setRetryCount(attempts);
            if (attempts >= MAX_ATTEMPTS) {
                event.setStatus(OutboxStatus.FAILED);
                event.setNextAttemptAt(null);
                log.error("Outbox event exhausted retries",
                        kv("eventId", event.getEventId()),
                        kv("topic", event.getTopic()),
                        kv("attempts", attempts),
                        kv("error", ex.getMessage()),
                        ex);
            } else {
                long backoffSeconds = Math.min(300L, 1L << attempts);
                event.setStatus(OutboxStatus.PENDING);
                event.setNextAttemptAt(Instant.now().plusSeconds(backoffSeconds));
                log.warn("Outbox publish failed, scheduled retry",
                        kv("eventId", event.getEventId()),
                        kv("topic", event.getTopic()),
                        kv("attempts", attempts),
                        kv("backoffSeconds", backoffSeconds),
                        kv("error", ex.getMessage()));
            }
            repository.save(event);
        });
    }
}
