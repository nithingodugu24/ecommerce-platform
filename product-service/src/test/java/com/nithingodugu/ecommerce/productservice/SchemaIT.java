package com.nithingodugu.ecommerce.productservice;

import com.nithingodugu.ecommerce.productservice.config.EventJsonConfig;
import com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto;
import com.nithingodugu.ecommerce.productservice.dto.EditProductRequestDto;
import com.nithingodugu.ecommerce.productservice.dto.PageResponse;
import com.nithingodugu.ecommerce.productservice.dto.ProductResponseDto;
import com.nithingodugu.ecommerce.productservice.exceptions.ProductNotFoundException;
import com.nithingodugu.ecommerce.productservice.outbox.KafkaTopics;
import com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.productservice.service.ProductService;
import com.nithingodugu.ecommerce.productservice.service.impl.ProductServiceImpl;
import com.nithingodugu.ecommerce.productservice.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("schema-test")
@SpringBootTest(
        classes = SchemaIT.Config.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.sql.init.mode=never",
                "spring.cache.type=simple",
                "management.tracing.enabled=false"
        }
)
class SchemaIT {

    @Configuration
    @Profile("schema-test")
    @EnableAutoConfiguration
    @EnableCaching
    @EntityScan({
            "com.nithingodugu.ecommerce.productservice.domain.entity",
            "com.nithingodugu.ecommerce.productservice.outbox.entity"
    })
    @EnableJpaRepositories({
            "com.nithingodugu.ecommerce.productservice.repository",
            "com.nithingodugu.ecommerce.productservice.outbox.repository"
    })
    @Import({ProductServiceImpl.class, IdGenerator.class, EventJsonConfig.class})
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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "product_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ProductService productService;

    @Autowired
    OutboxEventRepository outbox;

    @BeforeEach
    void resetTables() {
        jdbc.execute("truncate products, outbox_events restart identity");
    }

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
    void deactivationEvictsCacheAndWritesProductDeletedOutboxEvent() {
        ProductResponseDto created = productService.createProduct(new CreateProductRequestDto(
                "Noise Cancelling Headphones",
                "Over-ear audio",
                "https://example.test/headphones.jpg",
                new BigDecimal("2999.00"),
                "Electronics",
                15
        ));

        // Warm product cache
        assertEquals(created.productId(), productService.getProductById(created.productId()).productId());

        // Deactivate via editProduct -> must evict cache and publish product.deleted
        productService.editProduct(created.productId(), new EditProductRequestDto(
                created.name(),
                created.description(),
                created.image(),
                created.price(),
                created.category(),
                false
        ));

        assertThrows(ProductNotFoundException.class, () -> productService.getProductById(created.productId()));

        List<OutboxEvent> events = outbox.findAll();
        assertEquals(2, events.size());
        assertEquals(KafkaTopics.PRODUCT_CREATED, events.get(0).getTopic());
        assertEquals(KafkaTopics.PRODUCT_DELETED, events.get(1).getTopic());
    }

    @Test
    void searchFiltersByCategoryEscapesWildcardsAndRejectsUnknownSort() {
        productService.createProduct(new CreateProductRequestDto(
                "100% Cotton Shirt", "Breathable", null, new BigDecimal("799.00"), "Fashion", 10
        ));
        productService.createProduct(new CreateProductRequestDto(
                "1000W Mixer", "Kitchen", null, new BigDecimal("2499.00"), "Home & Kitchen", 5
        ));

        PageResponse<ProductResponseDto> wildcardResult = productService.findPublic(
                "", "100%", PageRequest.of(0, 10)
        );
        assertEquals(1, wildcardResult.getContent().size());
        assertEquals("100% Cotton Shirt", wildcardResult.getContent().get(0).name());

        PageResponse<ProductResponseDto> categoryResult = productService.findPublic(
                "Fashion", "", PageRequest.of(0, 10)
        );
        assertEquals(1, categoryResult.getContent().size());

        assertThrows(IllegalArgumentException.class, () ->
                productService.findPublic("", "", PageRequest.of(0, 10, Sort.by("unknownColumn")))
        );
    }
}
