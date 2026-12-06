package com.nithingodugu.ecommerce.orderservice;

import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResponse;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResult;
import com.nithingodugu.ecommerce.common.contract.product.ProductPriceDetail;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import com.nithingodugu.ecommerce.common.exceptions.OutOfStockException;
import com.nithingodugu.ecommerce.orderservice.config.EventJsonConfig;
import com.nithingodugu.ecommerce.orderservice.config.Inbox;
import com.nithingodugu.ecommerce.orderservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.orderservice.dto.CreateOrderRequest;
import com.nithingodugu.ecommerce.orderservice.dto.OrderItemRequest;
import com.nithingodugu.ecommerce.orderservice.dto.OrderResponse;
import com.nithingodugu.ecommerce.orderservice.exceptions.OrderNotFoundException;
import com.nithingodugu.ecommerce.orderservice.exceptions.ServiceUnavailableException;
import com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.orderservice.outbox.publisher.KafkaEventPublisher;
import com.nithingodugu.ecommerce.orderservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.orderservice.scheduler.OrderExpiryScheduler;
import com.nithingodugu.ecommerce.orderservice.scheduler.OutboxWorker;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
import com.nithingodugu.ecommerce.orderservice.service.impl.OrderServiceImpl;
import com.nithingodugu.ecommerce.orderservice.service.impl.RemoteOperations;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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
            "com.nithingodugu.ecommerce.orderservice.domain.entity",
            "com.nithingodugu.ecommerce.orderservice.outbox.entity"
    })
    @EnableJpaRepositories({
            "com.nithingodugu.ecommerce.orderservice.repository",
            "com.nithingodugu.ecommerce.orderservice.outbox.repository"
    })
    @Import({
            OrderServiceImpl.class,
            OrderExpiryScheduler.class,
            TransactionLocks.class,
            EventJsonConfig.class,
            OutboxWorker.class,
            Inbox.class
    })
    static class Config {
        @Bean
        KafkaEventPublisher publisher() {
            return mock(KafkaEventPublisher.class);
        }

        @Bean
        RemoteOperations remote() {
            return mock(RemoteOperations.class);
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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "order_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    OrderService service;

    @Autowired
    OrderExpiryScheduler expiryScheduler;

    @Autowired
    OutboxEventRepository outbox;

    @Autowired
    RemoteOperations remote;

    @BeforeEach
    void resetState() {
        jdbc.execute("truncate order_items, orders, outbox_events, processed_events restart identity cascade");
        reset(remote);
    }

    private void stubSuccessfulDependencies() {
        when(remote.getPricing(any())).thenReturn(new ProductsPricingResponse(
                ProductsPricingStatus.VERIFIED,
                "ok",
                List.of(new ProductPriceDetail("P", "Product", 1, new BigDecimal("12.34"), new BigDecimal("12.34"))),
                new BigDecimal("12.34")
        ));
        when(remote.reserveInventory(any())).thenReturn(
                new InventoryReservationResponse(InventoryReservationResult.SUCCESS, "ok")
        );
    }

    @Test
    void migrationsMatchTheEntityModel() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true",
                Integer.class
        );
        assertNotNull(applied);
        assertTrue(applied >= 2);
    }

    @Test
    void retriesReturnOneOrderRejectMismatchAndCompensateLatePayment() {
        stubSuccessfulDependencies();
        CreateOrderRequest request = new CreateOrderRequest(List.of(new OrderItemRequest("P", 1)), "same-key", null);

        OrderResponse first = service.createOrder("user", request);
        OrderResponse retry = service.createOrder("user", request);
        assertEquals(first.orderId(), retry.orderId());
        assertEquals(1, service.getMyOrders("user").size());
        assertNull(first.deliveryAddress());

        // Mismatched payload with same idempotency key is rejected
        assertThrows(IllegalStateException.class, () -> service.createOrder(
                "user",
                new CreateOrderRequest(List.of(new OrderItemRequest("P", 2)), "same-key", null)
        ));

        // Cancel order then deliver late payment -> remains CANCELLED and emits compensating order.cancelled event
        service.cancelOrder("user", first.orderId());
        service.processPaymentSuccessOrder(first.orderId());
        assertEquals("CANCELLED", service.getOrder("user", first.orderId()).status());

        List<OutboxEvent> cancelEvents = outbox.findAll().stream()
                .filter(e -> "order.cancelled".equals(e.getTopic()))
                .toList();
        assertEquals(2, cancelEvents.size());

        // Wrong owner throws OrderNotFoundException (404)
        assertThrows(OrderNotFoundException.class, () -> service.getOrder("another-user", first.orderId()));
    }

    @Test
    void distinguishesOutOfStockConflictFromDownstreamOutageAndExpiresStaleOrders() {
        when(remote.getPricing(any())).thenReturn(new ProductsPricingResponse(
                ProductsPricingStatus.FAILED, "Product service down", List.of(), null
        ));
        assertThrows(ServiceUnavailableException.class, () -> service.createOrder(
                "u1", new CreateOrderRequest(List.of(new OrderItemRequest("P", 1)), "k-down", null)
        ));

        when(remote.getPricing(any())).thenReturn(new ProductsPricingResponse(
                ProductsPricingStatus.VERIFIED,
                "ok",
                List.of(new ProductPriceDetail("P", "Product", 1, new BigDecimal("12.34"), new BigDecimal("12.34"))),
                new BigDecimal("12.34")
        ));
        when(remote.reserveInventory(any())).thenReturn(
                new InventoryReservationResponse(InventoryReservationResult.OUT_OF_STOCK, "Out of stock")
        );
        assertThrows(OutOfStockException.class, () -> service.createOrder(
                "u1", new CreateOrderRequest(List.of(new OrderItemRequest("P", 1)), "k-oos", null)
        ));

        // Create a real PENDING order, backdate created_at, and verify expiry scheduler marks FAILED + emits order.failed
        when(remote.reserveInventory(any())).thenReturn(
                new InventoryReservationResponse(InventoryReservationResult.SUCCESS, "ok")
        );
        OrderResponse created = service.createOrder(
                "u1", new CreateOrderRequest(List.of(new OrderItemRequest("P", 1)), "k-exp", null)
        );
        jdbc.update("update orders set created_at = now() - interval '45 minutes' where order_id = ?", created.orderId());

        expiryScheduler.expire();

        assertEquals("FAILED", service.getOrder("u1", created.orderId()).status());
        assertTrue(outbox.findAll().stream().anyMatch(e -> "order.failed".equals(e.getTopic())));
    }
}
