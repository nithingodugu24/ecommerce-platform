package com.nithingodugu.ecommerce.inventoryservice;

import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationItem;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationRequest;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import com.nithingodugu.ecommerce.common.event.ProductDeletedEvent;
import com.nithingodugu.ecommerce.inventoryservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.Inventory;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.InventoryReservation;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.ReservationStatus;
import com.nithingodugu.ecommerce.inventoryservice.exceptions.InventoryNotFoundException;
import com.nithingodugu.ecommerce.inventoryservice.repository.InventoryRepository;
import com.nithingodugu.ecommerce.inventoryservice.repository.InventoryReservationRepository;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import com.nithingodugu.ecommerce.inventoryservice.service.impl.InventoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("schema-test")
@SpringBootTest(
        classes = InventoryIT.Config.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.sql.init.mode=never",
                "management.tracing.enabled=false"
        }
)
class InventoryIT {

    @Configuration
    @Profile("schema-test")
    @EnableAutoConfiguration
    @EntityScan("com.nithingodugu.ecommerce.inventoryservice.domain.entity")
    @EnableJpaRepositories("com.nithingodugu.ecommerce.inventoryservice.repository")
    @Import({InventoryServiceImpl.class, TransactionLocks.class})
    static class Config {}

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
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    InventoryService service;

    @Autowired
    InventoryRepository inventory;

    @Autowired
    InventoryReservationRepository reservations;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("truncate reservation_items, inventory_reservations, inventory, processed_events restart identity cascade");
    }

    private void seed(String productId, int quantity) {
        service.handleProductCreated(new ProductCreatedEvent(productId, productId, quantity));
    }

    @Test
    void multiItemFailureRollsBackEveryStockChange() {
        seed("A", 5);
        seed("B", 1);

        assertThrows(IllegalStateException.class, () -> service.reservation(new InventoryReservationRequest(
                "O1",
                List.of(new InventoryReservationItem("A", 3), new InventoryReservationItem("B", 2))
        )));

        assertEquals(5, inventory.findByProductId("A").orElseThrow().getAvailableQuantity());
        assertEquals(0, inventory.findByProductId("A").orElseThrow().getReservedQuantity());
        assertEquals(0, reservations.count());
    }

    @Test
    void competingBuyersNeverOversell() throws Exception {
        seed("HOT", 5);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Callable<Boolean>> attempts = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String orderId = "BUY-" + i;
            attempts.add(() -> {
                try {
                    service.reservation(new InventoryReservationRequest(
                            orderId,
                            List.of(new InventoryReservationItem("HOT", 1))
                    ));
                    return true;
                } catch (IllegalStateException ex) {
                    return false;
                }
            });
        }

        long won = 0;
        for (Future<Boolean> result : pool.invokeAll(attempts)) {
            if (result.get()) won++;
        }
        pool.shutdown();

        assertEquals(5, won);
        Inventory hot = inventory.findByProductId("HOT").orElseThrow();
        assertEquals(0, hot.getAvailableQuantity());
        assertEquals(5, hot.getReservedQuantity());
    }

    @Test
    void duplicateConcurrentCancellationReleasesStockOnce() throws Exception {
        seed("C", 10);
        service.reservation(new InventoryReservationRequest("O3", List.of(new InventoryReservationItem("C", 4))));

        OrderCancelledEvent event = new OrderCancelledEvent();
        event.setOrderId("O3");
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> {
                service.processOrderCancelled(event);
                return null;
            });
        }
        for (Future<Void> f : pool.invokeAll(tasks)) {
            f.get();
        }
        pool.shutdown();

        Inventory stock = inventory.findByProductId("C").orElseThrow();
        assertEquals(10, stock.getAvailableQuantity());
        assertEquals(0, stock.getReservedQuantity());
    }

    @Test
    void confirmCommitsStockAndCancelAfterCommitReturnsSoldStock() {
        seed("SOLD-1", 10);
        service.reservation(new InventoryReservationRequest("O-CONF", List.of(new InventoryReservationItem("SOLD-1", 3))));

        service.confirm("O-CONF");
        Inventory afterConfirm = inventory.findByProductId("SOLD-1").orElseThrow();
        assertEquals(7, afterConfirm.getAvailableQuantity());
        assertEquals(0, afterConfirm.getReservedQuantity());
        assertEquals(ReservationStatus.COMMITTED, reservations.findByOrderId("O-CONF").orElseThrow().getStatus());

        // Expiry cannot touch a committed reservation
        InventoryReservation committed = reservations.findByOrderId("O-CONF").orElseThrow();
        committed.setExpiresAt(LocalDateTime.now().minusHours(2));
        reservations.saveAndFlush(committed);
        service.expireReservation("O-CONF");
        assertEquals(ReservationStatus.COMMITTED, reservations.findByOrderId("O-CONF").orElseThrow().getStatus());

        // Cancelling a confirmed order returns sold stock once
        OrderCancelledEvent cancel = new OrderCancelledEvent();
        cancel.setOrderId("O-CONF");
        service.processOrderCancelled(cancel);
        assertEquals(10, inventory.findByProductId("SOLD-1").orElseThrow().getAvailableQuantity());
    }

    @Test
    void expireReservationReleasesStaleReservedStockAndTombstoneBlocksLateReserve() {
        seed("EXP-1", 8);
        service.reservation(new InventoryReservationRequest("O-EXP", List.of(new InventoryReservationItem("EXP-1", 3))));
        InventoryReservation stale = reservations.findByOrderId("O-EXP").orElseThrow();
        stale.setExpiresAt(LocalDateTime.now().minusMinutes(5));
        reservations.saveAndFlush(stale);

        service.expireReservation("O-EXP");
        assertEquals(8, inventory.findByProductId("EXP-1").orElseThrow().getAvailableQuantity());
        assertEquals(0, inventory.findByProductId("EXP-1").orElseThrow().getReservedQuantity());
        assertEquals(ReservationStatus.EXPIRED, reservations.findByOrderId("O-EXP").orElseThrow().getStatus());

        // Cancellation tombstone blocks late reserve with "Reservation is closed"
        OrderCancelledEvent cancel = new OrderCancelledEvent();
        cancel.setOrderId("O-TOMB");
        service.processOrderCancelled(cancel);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                service.reservation(new InventoryReservationRequest("O-TOMB", List.of(new InventoryReservationItem("EXP-1", 1))))
        );
        assertEquals("Reservation is closed", ex.getMessage());

        // Deactivation prevents future reservations and missing product throws 404 exception
        service.handleProductDeleted(new ProductDeletedEvent("EXP-1"));
        assertThrows(IllegalStateException.class, () ->
                service.reservation(new InventoryReservationRequest("O-AFTER-DEL", List.of(new InventoryReservationItem("EXP-1", 1))))
        );
        assertThrows(InventoryNotFoundException.class, () -> service.getInventory("DOES-NOT-EXIST"));
    }
}
