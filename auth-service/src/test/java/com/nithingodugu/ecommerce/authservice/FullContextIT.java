package com.nithingodugu.ecommerce.authservice;

import com.nithingodugu.ecommerce.authservice.domain.entity.User;
import com.nithingodugu.ecommerce.authservice.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "management.tracing.enabled=false",
        "spring.task.scheduling.enabled=false",
        "security.internal-key=test-internal-key",
        "jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.site-url=http://localhost:3000"
})
@AutoConfigureMockMvc
class FullContextIT {

    private static final String INTERNAL_KEY = "test-internal-key";
    private static final String SITE_ORIGIN = "http://localhost:3000";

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
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate refresh_tokens, users cascade");
    }

    @Test
    void healthIsPublicAndMissingInternalKeyIsRejected() throws Exception {
        mvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());
    }

    @Test
    void unknownEmailReturnsUnauthorizedAndEmailNormalizationPreventsCaseDuplicates() throws Exception {
        mvc.perform(post("/auth/login")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mvc.perform(post("/auth/register")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Buyer@Example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("buyer@example.test"));

        mvc.perform(post("/auth/register")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"BUYER@example.test\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict());

        mvc.perform(post("/auth/login")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"BUYER@EXAMPLE.TEST\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void refreshRotatesTokenRejectsBadOriginAndMissingCookie() throws Exception {
        registerAndLogin("session@example.test", "password123");
        Cookie cookie = loginCookie("session@example.test", "password123");

        // Missing cookie returns 401 (not 500)
        mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN))
                .andExpect(status().isUnauthorized());

        // Bad origin rejected with 403
        mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", "https://evil.example")
                        .cookie(cookie))
                .andExpect(status().isForbidden());

        // Matrix-parameter path bypass attempt is rejected (400 by StrictHttpFirewall or 403 by SessionOriginFilter)
        mvc.perform(post("/auth/refresh;x=1")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", "https://evil.example")
                        .cookie(cookie))
                .andExpect(status().is4xxClientError());

        // Valid refresh rotates cookie
        MvcResult rotated = mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .cookie(cookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie nextCookie = extractRefreshCookie(rotated);
        assertNotEquals(cookie.getValue(), nextCookie.getValue());

        // Old cookie is now revoked
        mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .cookie(cookie))
                .andExpect(status().isUnauthorized());

        // Logout revokes current cookie
        mvc.perform(post("/auth/logout")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .cookie(nextCookie))
                .andExpect(status().isNoContent());

        mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .cookie(nextCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentRefreshAllowsExactlyOneRotation() throws Exception {
        registerAndLogin("race@example.test", "password123");
        Cookie sharedCookie = loginCookie("race@example.test", "password123");

        ExecutorService pool = Executors.newFixedThreadPool(5);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(() -> mvc.perform(post("/auth/refresh")
                            .header("X-Internal-Key", INTERNAL_KEY)
                            .header("Origin", SITE_ORIGIN)
                            .cookie(sharedCookie))
                    .andReturn()
                    .getResponse()
                    .getStatus());
        }

        List<Future<Integer>> futures = pool.invokeAll(tasks);
        pool.shutdown();

        long successes = 0;
        long unauthorized = 0;
        for (Future<Integer> future : futures) {
            int code = future.get();
            if (code == 200) successes++;
            if (code == 401) unauthorized++;
        }

        assertEquals(1, successes);
        assertEquals(4, unauthorized);
    }

    @Test
    void passwordChangeAndAdminDisableRevokeActiveSessions() throws Exception {
        registerAndLogin("security@example.test", "password123");
        User user = userRepository.findByEmail("security@example.test").orElseThrow();
        Cookie cookie1 = loginCookie("security@example.test", "password123");

        // Change password revokes existing refresh tokens
        mvc.perform(put("/users/me/password")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", user.getId().toString())
                        .header("X-USER-ROLE", "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"password123\",\"newPassword\":\"newPassword456\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .cookie(cookie1))
                .andExpect(status().isUnauthorized());

        // Login with new password works
        Cookie cookie2 = loginCookie("security@example.test", "newPassword456");

        // Non-admin cannot disable users
        mvc.perform(patch("/users/" + user.getId() + "/status")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", user.getId().toString())
                        .header("X-USER-ROLE", "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isForbidden());

        // Admin disables user -> revokes refresh tokens and blocks login
        mvc.perform(patch("/users/" + user.getId() + "/status")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("X-USER-ID", UUID.randomUUID().toString())
                        .header("X-USER-ROLE", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        mvc.perform(post("/auth/refresh")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .cookie(cookie2))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/auth/login")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"security@example.test\",\"password\":\"newPassword456\"}"))
                .andExpect(status().isForbidden());
    }

    private void registerAndLogin(String email, String password) throws Exception {
        mvc.perform(post("/auth/register")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated());
    }

    private Cookie loginCookie(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/auth/login")
                        .header("X-Internal-Key", INTERNAL_KEY)
                        .header("Origin", SITE_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return extractRefreshCookie(result);
    }

    private Cookie extractRefreshCookie(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        assertNotNull(header);
        String value = header.substring(header.indexOf('=') + 1, header.indexOf(';'));
        return new Cookie("refresh_token", value);
    }
}
