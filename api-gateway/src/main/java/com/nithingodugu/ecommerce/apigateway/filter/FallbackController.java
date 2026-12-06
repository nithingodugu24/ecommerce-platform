package com.nithingodugu.ecommerce.apigateway.filter;

import com.nithingodugu.ecommerce.apigateway.dto.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
public class FallbackController {

    @RequestMapping("/fallback/payment")
    public ResponseEntity<ApiError> paymentFallback() {
        return unavailable("Payment Service temporarily unavailable");
    }

    @RequestMapping("/fallback/order")
    public ResponseEntity<ApiError> orderFallback() {
        return unavailable("Order Service temporarily unavailable");
    }

    @RequestMapping("/fallback/product")
    public ResponseEntity<ApiError> productFallback() {
        return unavailable("Product Service temporarily unavailable");
    }

    @RequestMapping("/fallback/inventory")
    public ResponseEntity<ApiError> inventoryFallback() {
        return unavailable("Inventory Service temporarily unavailable");
    }

    @RequestMapping("/fallback/auth")
    public ResponseEntity<ApiError> authFallback() {
        return unavailable("Authentication Service temporarily unavailable");
    }

    @RequestMapping("/fallback/cart")
    public ResponseEntity<ApiError> cartFallback() {
        return unavailable("Cart Service temporarily unavailable");
    }

    private ResponseEntity<ApiError> unavailable(String message) {
        ApiError error = ApiError.builder()
                .status(HttpStatus.SERVICE_UNAVAILABLE.value())
                .message(message)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(error.status()).body(error);
    }
}
