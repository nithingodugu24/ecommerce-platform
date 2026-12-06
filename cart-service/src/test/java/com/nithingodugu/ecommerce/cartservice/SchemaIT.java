package com.nithingodugu.ecommerce.cartservice;

import com.nithingodugu.ecommerce.cartservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.cartservice.contract.OrderResponse;
import com.nithingodugu.ecommerce.cartservice.dto.AddToCartRequest;
import com.nithingodugu.ecommerce.cartservice.dto.CartItemRequest;
import com.nithingodugu.ecommerce.cartservice.dto.CartResponse;
import com.nithingodugu.ecommerce.cartservice.exceptions.ItemNotFoundException;
import com.nithingodugu.ecommerce.cartservice.service.CartService;
import com.nithingodugu.ecommerce.cartservice.service.impl.CartServiceImpl;
import com.nithingodugu.ecommerce.cartservice.service.impl.RemoteOperations;
import com.nithingodugu.ecommerce.common.contract.product.ProductPriceDetail;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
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
import java.time.Instant;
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
    @EntityScan("com.nithingodugu.ecommerce.cartservice.domain.entity")
    @EnableJpaRepositories("com.nithingodugu.ecommerce.cartservice.repository")
    @Import({CartServiceImpl.class, TransactionLocks.class})
    static class Config {
        @Bean
        RemoteOperations remoteOperations() {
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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "cart_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CartService cartService;

    @Autowired
    RemoteOperations remote;

    @BeforeEach
    void resetState() {
        jdbc.execute("truncate cart_items, cart restart identity cascade");
        reset(remote);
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
    void addToCartMergesDuplicatesComputesSubtotalAndClearsOnCheckout() {
        when(remote.getPricing(any())).thenReturn(new ProductsPricingResponse(
                ProductsPricingStatus.VERIFIED,
                "ok",
                List.of(new ProductPriceDetail("PRD-1", "Headphones", 3, new BigDecimal("250.50"), new BigDecimal("751.50"))),
                new BigDecimal("751.50")
        ));

        CartResponse cart = cartService.addToCart("buyer-1", new AddToCartRequest(List.of(
                new CartItemRequest("PRD-1", 1),
                new CartItemRequest("PRD-1", 2)
        )));

        assertEquals(1, cart.items().size());
        assertEquals(3, cart.items().get(0).quantity());
        assertEquals(new BigDecimal("751.50"), cart.subtotal());

        // Removing missing item throws ItemNotFoundException
        assertThrows(ItemNotFoundException.class, () -> cartService.removeItem("buyer-1", "PRD-MISSING"));

        // Quantity cap enforced
        assertThrows(IllegalArgumentException.class, () -> cartService.addToCart("buyer-1", new AddToCartRequest(
                List.of(new CartItemRequest("PRD-1", 10000))
        )));

        // Checkout forwards order and clears cart
        when(remote.createOrderClient(any())).thenReturn(new OrderResponse(
                "ORD-1",
                "PENDING",
                new BigDecimal("751.50"),
                List.of(),
                Instant.now()
        ));
        OrderResponse order = cartService.checkout("buyer-1");
        assertEquals("ORD-1", order.orderId());
        assertTrue(cartService.getCart("buyer-1").items().isEmpty());
    }

    @Test
    void zeroQuantityUpdateDoesNotCreateEmptyCart() {
        CartResponse result = cartService.updateItemQuantity("new-user", "PRD-1", 0);
        assertTrue(result.items().isEmpty());
        Integer carts = jdbc.queryForObject("select count(*) from cart", Integer.class);
        assertEquals(0, carts);
    }
}
