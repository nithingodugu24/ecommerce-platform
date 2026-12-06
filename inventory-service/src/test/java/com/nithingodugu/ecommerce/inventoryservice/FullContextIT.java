package com.nithingodugu.ecommerce.inventoryservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "management.tracing.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.task.scheduling.enabled=false",
        "security.internal-key=test-internal-key"
})
@AutoConfigureMockMvc
class FullContextIT {

    private static final String INTERNAL_KEY = "test-internal-key";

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
    MockMvc mvc;

    @Test
    void enforcesAuthRbacAndNotFoundApiError() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());

        mvc.perform(get("/admin/inventory/MISSING-PRD"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/admin/inventory/MISSING-PRD")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "buyer-1")
                        .header("X-USER-ROLE", "USER"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/admin/inventory/MISSING-PRD")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "admin-1")
                        .header("X-USER-ROLE", "ADMIN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
