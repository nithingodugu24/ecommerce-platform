package com.nithingodugu.ecommerce.orderservice.dto;
public record CreateOrderRequest(
 @jakarta.validation.constraints.NotEmpty @jakarta.validation.constraints.Size(max=100) java.util.List<@jakarta.validation.Valid OrderItemRequest> items,
 @jakarta.validation.constraints.Size(max=100) String idempotencyKey,
 @jakarta.validation.Valid ShippingAddress address
) {
 public CreateOrderRequest(java.util.List<OrderItemRequest> items) { this(items,null,null); }
}
