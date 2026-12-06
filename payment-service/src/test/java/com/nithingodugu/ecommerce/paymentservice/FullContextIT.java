package com.nithingodugu.ecommerce.paymentservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "management.tracing.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "app.scheduling.enabled=false",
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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "payment_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void enforcesAuthOwnershipNotFoundAndWebhookSignatureValidation() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());

        // Missing internal key rejected on protected payment lookup
        mvc.perform(get("/payments/pay-missing"))
                .andExpect(status().isUnauthorized());

        // Authenticated lookup of missing payment returns 404 ApiError
        mvc.perform(get("/payments/pay-missing")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "buyer-1")
                        .header("X-USER-ROLE", "USER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Public webhook rejects missing Stripe-Signature with 400 ApiError (not 500)
        mvc.perform(post("/payments/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"evt_nosig\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Non-admin cannot retry failed refunds
        mvc.perform(post("/admin/refunds/pay-1/retry")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "buyer-1")
                        .header("X-USER-ROLE", "USER"))
                .andExpect(status().isForbidden());
    }
}
