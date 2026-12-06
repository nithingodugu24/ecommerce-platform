package com.nithingodugu.ecommerce.paymentservice.scheduler;

import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import com.nithingodugu.ecommerce.paymentservice.repository.PaymentRepository;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
@Component
@RequiredArgsConstructor
public class PaymentExpiryScheduler {

    private static final int BATCH_SIZE = 50;

    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;

    @Scheduled(fixedDelay = 60_000)
    public void paymentTimeout() {
        Instant cutoff = Instant.now().minus(15, ChronoUnit.MINUTES);
        List<Payment> stalePayments = paymentRepository.findStalePayments(
                PaymentStatus.PENDING,
                cutoff,
                PageRequest.of(0, BATCH_SIZE)
        );

        for (Payment payment : stalePayments) {
            try {
                paymentService.processPaymentFailed(payment, null, "TIMEOUT");
            } catch (Exception ex) {
                log.error("Failed to expire pending payment",
                        kv("paymentId", payment.getPaymentId()),
                        kv("orderId", payment.getOrderId()),
                        kv("error", ex.getMessage()),
                        ex);
            }
        }
    }
}
