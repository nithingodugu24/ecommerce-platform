package com.nithingodugu.ecommerce.apigateway.filter;

import com.nithingodugu.ecommerce.apigateway.security.jwt.JwtUtil;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtUtil jwtUtil;

    @Value("${security.internal-key}")
    private String internalKey;

    @Value("${security.public-endpoints}")
    private List<String> publicEndpoints;

    public JwtAuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public int getOrder() {
        return -10;
    }

    private boolean isPublicPath(String path) {
        if (publicEndpoints == null || path == null) {
            return false;
        }
        return publicEndpoints.stream()
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + "/"));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest sanitizedRequest = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("X-USER-ID");
                    headers.remove("X-USER-ROLE");
                    headers.remove("X-Internal-Key");
                    headers.set("X-Internal-Key", internalKey);
                })
                .build();

        exchange = exchange.mutate().request(sanitizedRequest).build();
        String path = exchange.getRequest().getURI().getPath();
        String requestId = exchange.getRequest().getHeaders().getFirst("X-Request-ID");

        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
            return chain.filter(exchange);
        }

        if (isPublicPath(path)) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization header");
        }

        try {
            String token = authHeader.substring(7).trim();
            Claims claims = jwtUtil.validateToken(token);
            String userId = claims.getSubject();
            Object roleClaim = claims.get("role");

            if (userId == null || userId.isBlank() || roleClaim == null || roleClaim.toString().isBlank()) {
                return writeError(exchange, HttpStatus.UNAUTHORIZED, "Invalid authentication token");
            }

            String userRole = roleClaim.toString();

            if ((path.equals("/admin") || path.startsWith("/admin/")) && !userRole.equalsIgnoreCase("ADMIN")) {
                log.warn("Forbidden admin access attempt",
                        kv("requestId", requestId),
                        kv("userId", userId),
                        kv("role", userRole),
                        kv("path", path)
                );
                return writeError(exchange, HttpStatus.FORBIDDEN, "Admin access required");
            }

            ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                    .header("X-USER-ID", userId)
                    .header("X-USER-ROLE", userRole)
                    .build();

            return chain.filter(exchange.mutate().request(mutatedRequest).build())
                    .contextWrite(ctx -> ctx
                            .put("userId", userId)
                            .put("userRole", userRole)
                    );
        } catch (Exception ex) {
            log.warn("JWT validation failed",
                    kv("requestId", requestId),
                    kv("error", ex.getMessage())
            );
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired token");
        }
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String message) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"status\":" + status.value()
                + ",\"message\":\"" + message
                + "\",\"timestamp\":\"" + Instant.now() + "\"}";
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
