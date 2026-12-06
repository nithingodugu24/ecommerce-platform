package com.nithingodugu.ecommerce.paymentservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsResponse;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsStatus;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.paymentservice.client.OrderClient;
import com.nithingodugu.ecommerce.paymentservice.config.EventJsonConfig;
import com.nithingodugu.ecommerce.paymentservice.config.Inbox;
import com.nithingodugu.ecommerce.paymentservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import com.nithingodugu.ecommerce.paymentservice.dto.PaymentCreateResponse;
import com.nithingodugu.ecommerce.paymentservice.exceptions.PaymentNotFoundException;
import com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider;
import com.nithingodugu.ecommerce.paymentservice.repository.PaymentRepository;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import com.nithingodugu.ecommerce.paymentservice.service.impl.OrderRemoteClient;
import com.nithingodugu.ecommerce.paymentservice.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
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
class SchemaIT {

    @Configuration
    @Profile("schema-test")
    @EnableAutoConfiguration
    @EntityScan({
            "com.nithingodugu.ecommerce.paymentservice.domain.entity",
            "com.nithingodugu.ecommerce.paymentservice.outbox.entity"
    })
    @EnableJpaRepositories({
            "com.nithingodugu.ecommerce.paymentservice.repository",
            "com.nithingodugu.ecommerce.paymentservice.outbox.repository"
    })
    @Import({
            PaymentServiceImpl.class,
            OrderRemoteClient.class,
            TransactionLocks.class,
            Inbox.class,
            EventJsonConfig.class
    })
    static class Config {
        @Bean
        OrderClient orderClient() {
            return mock(OrderClient.class);
        }

        @Bean
        StripeProvider stripeProvider() {
            return mock(StripeProvider.class);
        }
    }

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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "payment_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PaymentService service;

    @Autowired
    PaymentRepository payments;

    @Autowired
    OrderClient orderClient;

    @Autowired
    StripeProvider stripe;

    @Autowired
    ObjectMapper mapper;

    @Test
    void migrationsMatchTheEntityModel() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true",
                Integer.class
        );
        assertNotNull(applied);
        assertTrue(applied >= 3);
    }

    @Test
    void latePaymentAfterCancellationIsRefundedOnce() throws Exception {
        jdbc.execute("truncate payments, outbox_events, processed_events restart identity");
        reset(orderClient, stripe);
        when(stripe.getCurrency()).thenReturn("inr");
        when(orderClient.getOrderDetails("owner", "order")).thenReturn(
                new OrderDetailsResponse(OrderDetailsStatus.SUCCESS, "PENDING", new BigDecimal("12.34"), "PENDING")
        );
        when(stripe.checkout(anyString(), anyString(), any()))
                .thenReturn(mapper.readTree("{\"id\":\"cs_test_1\",\"url\":\"https://checkout.stripe.com/test\"}"));

        PaymentCreateResponse payment = service.pay("order", "owner");
        assertEquals(payment.paymentId(), service.pay("order", "owner").paymentId());
        assertThrows(PaymentNotFoundException.class, () -> service.getPayment(payment.paymentId(), "stranger"));

        OrderCancelledEvent cancel = new OrderCancelledEvent();
        cancel.setOrderId("order");
        cancel.setAmountPaid(new BigDecimal("12.34"));
        service.processRefund(cancel);

        ObjectNode event = mapper.createObjectNode();
        event.put("id", "evt_1");
        event.put("type", "checkout.session.completed");
        ObjectNode object = event.putObject("data").putObject("object");
        object.put("client_reference_id", payment.paymentId());
        object.put("id", "cs_test_1");
        object.put("amount_total", 1234);
        object.put("currency", "inr");
        object.put("payment_status", "paid");
        object.put("payment_intent", "pi_1");

        when(stripe.verify(any(byte[].class), eq("signature"))).thenReturn(event);
        service.handleProviderWebhook("body", "signature");
        service.handleProviderWebhook("body", "signature");

        assertEquals(PaymentStatus.REFUND_PENDING, payments.findByPaymentId(payment.paymentId()).orElseThrow().getStatus());

        when(stripe.refund(payment.paymentId(), "pi_1"))
                .thenReturn(mapper.readTree("{\"id\":\"re_1\",\"status\":\"succeeded\"}"));
        service.refundPending(payment.paymentId());
        service.refundPending(payment.paymentId());

        assertEquals(PaymentStatus.REFUNDED, payments.findByPaymentId(payment.paymentId()).orElseThrow().getStatus());
        verify(stripe, times(1)).refund(payment.paymentId(), "pi_1");
    }

    @Test
    void failedRefundCanStartOneNewAttempt() throws Exception {
        jdbc.execute("truncate payments, outbox_events, processed_events restart identity");
        reset(stripe);
        when(stripe.getCurrency()).thenReturn("inr");

        Payment payment = new Payment();
        payment.setPaymentId("refund-payment");
        payment.setOrderId("refund-order");
        payment.setAmount(new BigDecimal("1.00"));
        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payment.setProviderReference("pi_retry");
        payments.saveAndFlush(payment);

        when(stripe.refund("refund-payment", "pi_retry"))
                .thenReturn(mapper.readTree("{\"id\":\"re_failed\",\"status\":\"failed\"}"));
        service.refundPending("refund-payment");
        assertEquals(PaymentStatus.REFUND_FAILED, payments.findByPaymentId("refund-payment").orElseThrow().getStatus());

        service.retryFailedRefund("refund-payment");
        when(stripe.refund("refund-payment-retry-1", "pi_retry"))
                .thenReturn(mapper.readTree("{\"id\":\"re_succeeded\",\"status\":\"succeeded\"}"));
        service.refundPending("refund-payment");
        service.refundPending("refund-payment");

        assertEquals(PaymentStatus.REFUNDED, payments.findByPaymentId("refund-payment").orElseThrow().getStatus());
        verify(stripe, times(1)).refund("refund-payment-retry-1", "pi_retry");
    }

    @Test
    void permanentProviderRejectionEscalatesToRefundFailedAndBlocksLateWebhookRevival() throws Exception {
        jdbc.execute("truncate payments, outbox_events, processed_events restart identity");
        reset(stripe);
        when(stripe.getCurrency()).thenReturn("inr");

        Payment payment = new Payment();
        payment.setPaymentId("perm-fail-pay");
        payment.setOrderId("perm-fail-order");
        payment.setAmount(new BigDecimal("25.00"));
        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payment.setProviderSession("cs_perm_1");
        payment.setProviderReference("pi_perm_1");
        payment.setCancelRequested(true);
        payments.saveAndFlush(payment);

        when(stripe.refund("perm-fail-pay", "pi_perm_1"))
                .thenThrow(new com.nithingodugu.ecommerce.paymentservice.exceptions.ProviderRejectedException("charge_already_refunded"));

        service.refundPending("perm-fail-pay");
        Payment failed = payments.findByPaymentId("perm-fail-pay").orElseThrow();
        assertEquals(PaymentStatus.REFUND_FAILED, failed.getStatus());
        assertEquals("PROVIDER_REJECTED", failed.getErrorCode());

        // A second distinct Stripe success event must not reset REFUND_FAILED back to REFUND_PENDING
        ObjectNode replayEvent = mapper.createObjectNode();
        replayEvent.put("id", "evt_second_success");
        replayEvent.put("type", "checkout.session.completed");
        ObjectNode object = replayEvent.putObject("data").putObject("object");
        object.put("client_reference_id", "perm-fail-pay");
        object.put("id", "cs_perm_1");
        object.put("amount_total", 2500);
        object.put("currency", "inr");
        object.put("payment_status", "paid");
        object.put("payment_intent", "pi_perm_1");

        when(stripe.verify(any(byte[].class), eq("sig-replay"))).thenReturn(replayEvent);
        service.handleProviderWebhook("body", "sig-replay");

        assertEquals(PaymentStatus.REFUND_FAILED, payments.findByPaymentId("perm-fail-pay").orElseThrow().getStatus());
    }
}
