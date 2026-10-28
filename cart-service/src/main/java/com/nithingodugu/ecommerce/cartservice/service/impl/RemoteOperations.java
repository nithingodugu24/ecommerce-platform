package com.nithingodugu.ecommerce.cartservice.service.impl;
import com.nithingodugu.ecommerce.cartservice.client.OrderClient;
import com.nithingodugu.ecommerce.cartservice.client.ProductClient;
import com.nithingodugu.ecommerce.cartservice.contract.CreateOrderRequest;
import com.nithingodugu.ecommerce.cartservice.contract.OrderItemRequest;
import com.nithingodugu.ecommerce.cartservice.contract.OrderResponse;
import com.nithingodugu.ecommerce.cartservice.domain.entity.Cart;
import com.nithingodugu.ecommerce.cartservice.domain.entity.CartItem;
import com.nithingodugu.ecommerce.cartservice.dto.AddToCartRequest;
import com.nithingodugu.ecommerce.cartservice.dto.CartItemRequest;
import com.nithingodugu.ecommerce.cartservice.dto.CartItemResponse;
import com.nithingodugu.ecommerce.cartservice.dto.CartResponse;
import com.nithingodugu.ecommerce.cartservice.exceptions.CartNotFoundException;
import com.nithingodugu.ecommerce.cartservice.exceptions.ItemNotFoundException;
import com.nithingodugu.ecommerce.cartservice.exceptions.ServiceUnavailableException;
import com.nithingodugu.ecommerce.cartservice.repository.CartRepository;
import com.nithingodugu.ecommerce.cartservice.service.CartService;
import com.nithingodugu.ecommerce.common.contract.product.*;
import com.nithingodugu.ecommerce.common.exceptions.InvalidProductException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import static net.logstash.logback.argument.StructuredArguments.kv;
@Service
@lombok.RequiredArgsConstructor
@Slf4j
public class RemoteOperations {
    private final ProductClient productClient;
    private final OrderClient orderClient;
    @CircuitBreaker(name = "orderService", fallbackMethod = "orderFallback")
    public OrderResponse createOrderClient(CreateOrderRequest request) {
        return orderClient.createOrder(request);
    }

    public OrderResponse orderFallback(CreateOrderRequest request, Exception ex) {
        log.error("Order service failed", kv("error", ex));
        throw new RuntimeException("Order service temporarily unavailable. Please try again.");
    }

    @CircuitBreaker(name = "productService", fallbackMethod = "productFallback")
    public ProductsPricingResponse getPricing(ProductsPricingRequest request) {
        return productClient.quote(request);
    }

    public ProductsPricingResponse productFallback(ProductsPricingRequest request, Exception ex) {
        log.error("Product service failed",
                kv("error", ex));

        return new ProductsPricingResponse(
                ProductsPricingStatus.FAILED,
                "Product service unavailable",
                List.of(),
                null
        );
    }

}
