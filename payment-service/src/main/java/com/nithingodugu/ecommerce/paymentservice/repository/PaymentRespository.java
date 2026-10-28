package com.nithingodugu.ecommerce.paymentservice.repository;

import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRespository extends JpaRepository<Payment, Long> {
    List<Payment> findByStatus(PaymentStatus status);

    @org.springframework.data.jpa.repository.Query("select p.orderId from Payment p where p.paymentId=:id")
    Optional<String> orderIdForPayment(String id);
    Optional<Payment> findByOrderId(String orderId);

    Optional<Payment> findByPaymentId(String paymentId);

    List<Payment> findByStatusAndCreatedAtBefore(PaymentStatus status, Instant createdAt);
}
