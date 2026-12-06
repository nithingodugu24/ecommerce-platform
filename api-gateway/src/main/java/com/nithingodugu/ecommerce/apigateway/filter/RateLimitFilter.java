package com.nithingodugu.ecommerce.apigateway.filter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private static final int MAX_BUCKETS = 10000;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Value("${security.rate-limit.auth-per-minute:20}")
    private int authLimitPerMinute = 20;

    @Value("${security.rate-limit.checkout-per-minute:30}")
    private int checkoutLimitPerMinute = 30;

    private record Bucket(long minute, int count) {}

    @Override
    public int getOrder() {
        return -5;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        HttpMethod method = exchange.getRequest().getMethod();
        String path = exchange.getRequest().getURI().getPath();

        boolean isAuthRoute = (HttpMethod.POST.equals(method) && path.startsWith("/auth/"))
                || (HttpMethod.PUT.equals(method) && path.equals("/users/me/password"));
        boolean isCheckoutRoute = HttpMethod.POST.equals(method)
                && (path.equals("/orders")
                || path.equals("/cart/checkout")
                || path.startsWith("/payments/pay/"));

        if (!isAuthRoute && !isCheckoutRoute) {
            return chain.filter(exchange);
        }

        long currentMinute = System.currentTimeMillis() / 60000L;
        if (buckets.size() > MAX_BUCKETS) {
            buckets.entrySet().removeIf(entry -> entry.getValue().minute() < currentMinute);
            if (buckets.size() > MAX_BUCKETS) {
                buckets.clear();
            }
        }

        String peer = exchange.getRequest().getRemoteAddress() == null
                ? "unknown"
                : exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
        String principal = exchange.getRequest().getHeaders().getFirst("X-USER-ID");

        String key = isAuthRoute
                ? peer + ":auth"
                : (principal == null || principal.isBlank() ? peer : principal) + ":checkout";
        int limit = isAuthRoute ? authLimitPerMinute : checkoutLimitPerMinute;

        Bucket updated = buckets.compute(key, (k, previous) ->
                previous == null || previous.minute() != currentMinute
                        ? new Bucket(currentMinute, 1)
                        : new Bucket(currentMinute, previous.count() + 1)
        );

        if (updated.count() > limit) {
            exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            exchange.getResponse().getHeaders().set("Retry-After", "60");
            exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
            String body = "{\"status\":429,\"message\":\"Too many requests. Please try again later.\",\"timestamp\":\""
                    + Instant.now() + "\"}";
            DataBuffer buffer = exchange.getResponse().bufferFactory()
                    .wrap(body.getBytes(StandardCharsets.UTF_8));
            return exchange.getResponse().writeWith(Mono.just(buffer));
        }

        return chain.filter(exchange);
    }
}
