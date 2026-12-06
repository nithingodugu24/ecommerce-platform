package com.nithingodugu.ecommerce.inventoryservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.Inventory;
import com.nithingodugu.ecommerce.inventoryservice.repository.InventoryRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "management.tracing.enabled=false",
        "spring.task.scheduling.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.group-id=inventory-it-group",
        "spring.kafka.listener.auto-startup=true",
        "security.internal-key=test-internal-key"
})
@EmbeddedKafka(
        partitions = 1,
        topics = {"product.created", "product.created.DLT", "order.cancelled", "order.cancelled.DLT"}
)
class KafkaDeliveryIT {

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
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    InventoryRepository inventoryRepository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    EmbeddedKafkaBroker broker;

    @BeforeEach
    void reset() {
        jdbc.execute("truncate reservation_items, inventory_reservations, inventory, processed_events restart identity cascade");
    }

    @Test
    void processesValidEventsWithDeduplicationAndRoutesPoisonPayloadToDlt() throws Exception {
        String payload = mapper.writeValueAsString(new ProductCreatedEvent("KAFKA-PRD-1", "Speaker", 12));
        ProducerRecord<String, String> record = new ProducerRecord<>("product.created", "KAFKA-PRD-1", payload);
        record.headers().add("eventId", "evt-kafka-1".getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record).get();
        // Send duplicate with same eventId
        kafkaTemplate.send(record).get();

        long deadline = System.currentTimeMillis() + 10_000;
        while (inventoryRepository.findAnyByProductId("KAFKA-PRD-1").isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }

        Inventory saved = inventoryRepository.findAnyByProductId("KAFKA-PRD-1").orElseThrow();
        assertEquals(12, saved.getAvailableQuantity());

        // Send poison JSON payload -> must route straight to order.cancelled.DLT
        ProducerRecord<String, String> poison = new ProducerRecord<>("order.cancelled", "bad-order", "{not-json");
        poison.headers().add("eventId", "evt-poison-1".getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(poison).get();

        Map<String, Object> consumerProps = KafkaTestUtils.consumerProps(broker, "dlt-verifier", false);
        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        try (KafkaConsumer<String, String> dltConsumer = new KafkaConsumer<>(consumerProps)) {
            dltConsumer.subscribe(List.of("order.cancelled.DLT"));
            ConsumerRecord<String, String> dltRecord = KafkaTestUtils.getSingleRecord(
                    dltConsumer, "order.cancelled.DLT", Duration.ofSeconds(10)
            );
            assertEquals("{not-json", dltRecord.value());
        }
    }
}
