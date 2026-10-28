package com.nithingodugu.ecommerce.paymentservice.domain.entity;

import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(
        name = "payments",
        indexes = {
                @Index(name = "idx_payment_id", columnList = "paymentId"),
                @Index(name = "idx_order_id", columnList = "orderId")
        }
)
public class Payment {
    @Version
    private Long version;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String paymentId;

    @Column(nullable = false, unique = true)
    private String orderId;

    @Column(nullable = false, precision=19, scale=2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    private String providerReference;
    private String userId;
    private String providerSession;
    @Column(columnDefinition="text")
    private String gatewayUrl;
    private String refundId;
    private int refundAttempt;
    private boolean cancelRequested;


    private String errorCode;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

}
