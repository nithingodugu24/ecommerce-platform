package com.nithingodugu.ecommerce.productservice.scheduler;
import com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.productservice.outbox.publisher.KafkaEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
@Component
@RequiredArgsConstructor
public class OutboxWorker {
 private final OutboxEventRepository repository;
 private final KafkaEventPublisher publisher;
 @Transactional
 public boolean publishNext() {
  var candidate=repository.claimNext(); if(candidate.isEmpty()) return false;
  var event=candidate.get();
  var telemetry=io.opentelemetry.api.GlobalOpenTelemetry.get();
  var builder=telemetry.getTracer("outbox").spanBuilder("outbox.publish");
  if(event.getOriginalTraceId()!=null && event.getOriginalSpanId()!=null)builder.addLink(io.opentelemetry.api.trace.SpanContext.createFromRemoteParent(event.getOriginalTraceId(),event.getOriginalSpanId(),io.opentelemetry.api.trace.TraceFlags.getSampled(),io.opentelemetry.api.trace.TraceState.getDefault()));
  var span=builder.startSpan();
  try(var scope=span.makeCurrent()) {
   publisher.publish(event.getTopic(),event.getAggregateId(),event.getPayload(),event.getRequestId(),event.getEventId()).get(5,TimeUnit.SECONDS);
   event.setStatus(OutboxStatus.PROCESSED); event.setProcessedAt(Instant.now());
  } catch(Exception ex) {
   if(ex instanceof InterruptedException) Thread.currentThread().interrupt();
   int attempts=event.getRetryCount()+1;event.setRetryCount(attempts);
   event.setStatus(attempts>=5?OutboxStatus.FAILED:OutboxStatus.PENDING);
   event.setNextAttemptAt(Instant.now().plusSeconds(Math.min(300,1L<<attempts)));
  }
  span.end();
  repository.save(event);return true;
 }
}
