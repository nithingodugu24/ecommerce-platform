package com.nithingodugu.ecommerce.orderservice.controller;

import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import com.nithingodugu.ecommerce.orderservice.dto.AdminOrderResponse;
import com.nithingodugu.ecommerce.orderservice.dto.AdminOrderSummaryResponse;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminOrdersController {

    private final OrderService orderService;

    @GetMapping
    public Page<AdminOrderResponse> getOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return orderService.getAdminOrders(status, search, pageable);
    }

    @GetMapping("/summary")
    public AdminOrderSummaryResponse getSummary() {
        return orderService.getAdminOrderSummary();
    }

    @GetMapping("/{orderId}")
    public AdminOrderResponse getOrder(@PathVariable String orderId) {
        return orderService.getAdminOrder(orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public AdminOrderResponse cancelOrder(@PathVariable String orderId) {
        return orderService.cancelOrderAsAdmin(orderId);
    }
}
