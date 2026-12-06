package com.nithingodugu.ecommerce.cartservice.service.impl;

import com.nithingodugu.ecommerce.cartservice.client.OrderClient;
import com.nithingodugu.ecommerce.cartservice.client.ProductClient;
import com.nithingodugu.ecommerce.cartservice.contract.CreateOrderRequest;
import com.nithingodugu.ecommerce.cartservice.contract.OrderResponse;
import com.nithingodugu.ecommerce.cartservice.exceptions.ServiceUnavailableException;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@RequiredArgsConstructor
@Slf4j
public class RemoteOperations {

    private final ProductClient productClient;
    private final OrderClient orderClient;

    @CircuitBreaker(name = "orderService", fallbackMethod = "orderFallback")
    public OrderResponse createOrderClient(CreateOrderRequest request) {
        return orderClient.createOrder(request);
    }

    public OrderResponse orderFallback(CreateOrderRequest request, Exception ex) {
        if (ex instanceof FeignException feignEx && feignEx.status() >= 400 && feignEx.status() < 500) {
            throw feignEx;
        }
        log.error("Order service failed", kv("error", ex.getMessage()), ex);
        throw new ServiceUnavailableException("Order service temporarily unavailable. Please try again.");
    }

    @CircuitBreaker(name = "productService", fallbackMethod = "productFallback")
    public ProductsPricingResponse getPricing(ProductsPricingRequest request) {
        return productClient.quote(request);
    }

    public ProductsPricingResponse productFallback(ProductsPricingRequest request, Exception ex) {
        log.error("Product service failed", kv("error", ex.getMessage()), ex);
        return new ProductsPricingResponse(
                ProductsPricingStatus.FAILED,
                "Product service unavailable",
                List.of(),
                null
        );
    }
}
