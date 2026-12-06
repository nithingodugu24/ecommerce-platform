package com.nithingodugu.ecommerce.orderservice.scheduler;

import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import com.nithingodugu.ecommerce.orderservice.repository.OrderRepository;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
@Component
@RequiredArgsConstructor
public class OrderExpiryScheduler {

    private static final int BATCH_SIZE = 50;

    private final OrderRepository repository;
    private final OrderService service;

    @Scheduled(fixedDelay = 60000)
    public void expire() {
        Instant cutoff = Instant.now().minusSeconds(1800);
        for (OrderStatus state : List.of(OrderStatus.CREATED, OrderStatus.PENDING)) {
            List<String> expiredIds = repository.findExpiredOrderIds(state, cutoff, PageRequest.of(0, BATCH_SIZE));
            for (String orderId : expiredIds) {
                try {
                    service.processPaymentFailedOrder(orderId);
                } catch (Exception ex) {
                    log.error("Failed to expire abandoned order",
                            kv("orderId", orderId),
                            kv("state", state),
                            kv("error", ex.getMessage()),
                            ex);
                }
            }
        }
    }
}
