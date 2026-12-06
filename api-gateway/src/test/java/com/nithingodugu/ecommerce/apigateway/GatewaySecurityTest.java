package com.nithingodugu.ecommerce.apigateway;

import com.nithingodugu.ecommerce.apigateway.dto.ApiError;
import com.nithingodugu.ecommerce.apigateway.exceptions.GlobalExceptionHandler;
import com.nithingodugu.ecommerce.apigateway.filter.FallbackController;
import com.nithingodugu.ecommerce.apigateway.filter.JwtAuthenticationFilter;
import com.nithingodugu.ecommerce.apigateway.filter.RateLimitFilter;
import com.nithingodugu.ecommerce.apigateway.security.jwt.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GatewaySecurityTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    private JwtUtil jwtUtil;
    private JwtAuthenticationFilter authFilter;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);

        authFilter = new JwtAuthenticationFilter(jwtUtil);
        ReflectionTestUtils.setField(authFilter, "internalKey", "trusted-key");
        ReflectionTestUtils.setField(authFilter, "publicEndpoints", List.of("/auth", "/products", "/payments/webhook"));
    }

    private String signToken(String subject, String role, long offsetMillis) {
        return Jwts.builder()
                .setSubject(subject)
                .claim("role", role)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + offsetMillis))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    void publicRoutesStripForgedHeadersAndInjectTrustedKey() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/products")
                        .header("X-USER-ID", "forged-user")
                        .header("X-USER-ROLE", "ADMIN")
                        .header("X-Internal-Key", "forged-key")
        );
        AtomicReference<HttpHeaders> forwarded = new AtomicReference<>();

        authFilter.filter(exchange, next -> {
            forwarded.set(next.getRequest().getHeaders());
            return Mono.empty();
        }).block();

        assertNotNull(forwarded.get());
        assertNull(forwarded.get().getFirst("X-USER-ID"));
        assertNull(forwarded.get().getFirst("X-USER-ROLE"));
        assertEquals("trusted-key", forwarded.get().getFirst("X-Internal-Key"));
    }

    @Test
    void pathPrefixBoundaryPreventsPublicBypass() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/products-internal")
        );

        authFilter.filter(exchange, next -> Mono.empty()).block();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void validJwtForwardsUserIdentityHeaders() {
        String token = signToken("user-123", "USER", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        );
        AtomicReference<HttpHeaders> forwarded = new AtomicReference<>();

        authFilter.filter(exchange, next -> {
            forwarded.set(next.getRequest().getHeaders());
            return Mono.empty();
        }).block();

        assertNotNull(forwarded.get());
        assertEquals("user-123", forwarded.get().getFirst("X-USER-ID"));
        assertEquals("USER", forwarded.get().getFirst("X-USER-ROLE"));
        assertEquals("trusted-key", forwarded.get().getFirst("X-Internal-Key"));
    }

    @Test
    void expiredJwtIsRejectedWithUnauthorized() {
        String expiredToken = signToken("user-123", "USER", -10_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken)
        );

        authFilter.filter(exchange, next -> Mono.empty()).block();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void nonAdminHittingAdminRouteReceivesForbidden() {
        String userToken = signToken("user-123", "USER", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
        );

        authFilter.filter(exchange, next -> Mono.empty()).block();
        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
    }

    @Test
    void adminHittingAdminRouteIsAllowed() {
        String adminToken = signToken("admin-1", "ADMIN", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
        );
        AtomicReference<HttpHeaders> forwarded = new AtomicReference<>();

        authFilter.filter(exchange, next -> {
            forwarded.set(next.getRequest().getHeaders());
            return Mono.empty();
        }).block();

        assertNotNull(forwarded.get());
        assertEquals("ADMIN", forwarded.get().getFirst("X-USER-ROLE"));
    }

    @Test
    void rateLimitEnforcesAuthAndCartCheckoutThresholds() {
        RateLimitFilter rateLimiter = new RateLimitFilter();
        ReflectionTestUtils.setField(rateLimiter, "authLimitPerMinute", 2);
        ReflectionTestUtils.setField(rateLimiter, "checkoutLimitPerMinute", 2);

        for (int i = 0; i < 2; i++) {
            MockServerWebExchange ok = MockServerWebExchange.from(
                    MockServerHttpRequest.post("/cart/checkout")
                            .remoteAddress(new InetSocketAddress("127.0.0.1", 12345))
                            .header("X-USER-ID", "buyer-1")
            );
            rateLimiter.filter(ok, next -> Mono.empty()).block();
            assertNull(ok.getResponse().getStatusCode());
        }

        MockServerWebExchange blocked = MockServerWebExchange.from(
                MockServerHttpRequest.post("/cart/checkout")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 12345))
                        .header("X-USER-ID", "buyer-1")
        );
        rateLimiter.filter(blocked, next -> Mono.empty()).block();
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getResponse().getStatusCode());
        assertEquals("60", blocked.getResponse().getHeaders().getFirst("Retry-After"));
    }

    @Test
    void fallbackAndExceptionHandlerHideInternalDetails() {
        FallbackController fallback = new FallbackController();
        ResponseEntity<ApiError> unavailable = fallback.orderFallback();
        assertEquals(503, unavailable.getStatusCode().value());
        assertNotNull(unavailable.getBody());

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<ApiError> internal = handler.handleGeneric(new RuntimeException("jdbc:postgresql://secret"));
        assertEquals(500, internal.getStatusCode().value());
        assertEquals("Internal server error", internal.getBody().message());
    }
}
