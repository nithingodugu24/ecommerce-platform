package com.nithingodugu.ecommerce.paymentservice.scheduler;

import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import com.nithingodugu.ecommerce.paymentservice.repository.PaymentRepository;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
@Component
@RequiredArgsConstructor
public class RefundScheduler {

    private final PaymentRepository repository;
    private final PaymentService service;

    @Scheduled(fixedDelay = 60000)
    public void retry() {
        List<Payment> pendingRefunds = repository.findTop100ByStatusOrderByUpdatedAtDesc(PaymentStatus.REFUND_PENDING);
        for (Payment payment : pendingRefunds) {
            try {
                service.refundPending(payment.getPaymentId());
            } catch (Exception ex) {
                log.warn("Refund reconciliation attempt failed",
                        kv("paymentId", payment.getPaymentId()),
                        kv("orderId", payment.getOrderId()),
                        kv("error", ex.getMessage()),
                        ex);
            }
        }
    }
}
