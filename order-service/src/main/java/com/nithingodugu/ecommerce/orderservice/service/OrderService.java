package com.nithingodugu.ecommerce.orderservice.service;

import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsResponse;
import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import com.nithingodugu.ecommerce.orderservice.dto.AdminOrderResponse;
import com.nithingodugu.ecommerce.orderservice.dto.AdminOrderSummaryResponse;
import com.nithingodugu.ecommerce.orderservice.dto.CreateOrderRequest;
import com.nithingodugu.ecommerce.orderservice.dto.OrderResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface OrderService {

    OrderResponse createOrder(String userId, CreateOrderRequest request);

    OrderResponse cancelOrder(String userId, String orderId);

    OrderResponse getOrder(String userId, String orderId);

    List<OrderResponse> getMyOrders(String userId);

    Page<AdminOrderResponse> getAdminOrders(OrderStatus status, String search, Pageable pageable);

    AdminOrderResponse getAdminOrder(String orderId);

    AdminOrderResponse cancelOrderAsAdmin(String orderId);

    AdminOrderSummaryResponse getAdminOrderSummary();

    OrderDetailsResponse getInternalOrderDetails(String userId, String orderId);

    void processPaymentSuccessOrder(String orderId);

    void processPaymentFailedOrder(String orderId);
}
