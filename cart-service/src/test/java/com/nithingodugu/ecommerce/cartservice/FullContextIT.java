package com.nithingodugu.ecommerce.cartservice;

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
            url = url.substring(0, url.lastIndexOf('/') + 1) + "cart_service_test";
            registry.add("spring.datasource.username", () -> "ecommerce");
            registry.add("spring.datasource.password", () -> "");
        }
        String jdbcUrl = url;
        registry.add("spring.datasource.url", () -> jdbcUrl);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void enforcesInternalAuthAndStandardApiErrorsOnCartEndpoints() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());

        // Missing internal key rejected
        mvc.perform(get("/cart"))
                .andExpect(status().isUnauthorized());

        // Missing user principal rejected
        mvc.perform(get("/cart")
                        .header("X-Internal-Key", INTERNAL_KEY))
                .andExpect(status().isUnauthorized());

        // Authenticated user receives empty cart with subtotal
        mvc.perform(get("/cart")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "buyer-1")
                        .header("X-USER-ROLE", "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.subtotal").value(0.00));

        // Negative quantity rejected with 400 ApiError
        mvc.perform(put("/cart/items/PRD-1")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "buyer-1")
                        .header("X-USER-ROLE", "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("quantity"));

        // Removing item from nonexistent cart returns 404 ApiError
        mvc.perform(delete("/cart/items/PRD-404")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", "buyer-missing")
                        .header("X-USER-ROLE", "USER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
