package com.nithingodugu.ecommerce.paymentservice.repository;

import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByStatus(PaymentStatus status);

    List<Payment> findTop100ByStatusOrderByUpdatedAtDesc(PaymentStatus status);

    @Query("select p.orderId from Payment p where p.paymentId = :id")
    Optional<String> orderIdForPayment(@Param("id") String id);

    Optional<Payment> findByOrderId(String orderId);

    Optional<Payment> findByPaymentId(String paymentId);

    @Query("""
            select p from Payment p
            where p.status = :status
              and p.createdAt < :cutoff
            order by p.createdAt asc
            """)
    List<Payment> findStalePayments(
            @Param("status") PaymentStatus status,
            @Param("cutoff") Instant cutoff,
            Pageable pageable
    );
}
