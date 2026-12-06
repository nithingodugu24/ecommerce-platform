package com.nithingodugu.ecommerce.authservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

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
                "management.tracing.enabled=false"
        }
)
class SchemaIT {

    @Configuration
    @Profile("schema-test")
    @EnableAutoConfiguration
    @EntityScan("com.nithingodugu.ecommerce.authservice.domain.entity")
    @EnableJpaRepositories("com.nithingodugu.ecommerce.authservice.repository")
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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "auth_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void migrationsMatchTheEntityModel() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true",
                Integer.class
        );
        assertNotNull(applied);
        assertTrue(applied >= 2);
    }
}
