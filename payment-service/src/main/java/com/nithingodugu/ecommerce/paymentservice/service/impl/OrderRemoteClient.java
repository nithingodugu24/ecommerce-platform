package com.nithingodugu.ecommerce.paymentservice.service.impl;

import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsResponse;
import com.nithingodugu.ecommerce.paymentservice.client.OrderClient;
import com.nithingodugu.ecommerce.paymentservice.exceptions.ServiceUnavailableException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderRemoteClient {

    private final OrderClient orderClient;

    @CircuitBreaker(name = "orderService", fallbackMethod = "orderFallback")
    public OrderDetailsResponse getOrderDetails(String userId, String orderId) {
        return orderClient.getOrderDetails(userId, orderId);
    }

    public OrderDetailsResponse orderFallback(String userId, String orderId, Exception ex) {
        if (ex instanceof FeignException feignEx && feignEx.status() >= 400 && feignEx.status() < 500) {
            throw feignEx;
        }
        log.error("Order service lookup failed",
                kv("orderId", orderId),
                kv("error", ex.getMessage()),
                ex);
        throw new ServiceUnavailableException("Order service temporarily unavailable");
    }
}
