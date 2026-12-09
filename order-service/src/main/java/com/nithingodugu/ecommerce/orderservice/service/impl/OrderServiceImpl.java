package com.nithingodugu.ecommerce.orderservice.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationItem;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationRequest;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResponse;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResult;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsResponse;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsStatus;
import com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.OrderConfirmedEvent;
import com.nithingodugu.ecommerce.common.event.OrderItemEvent;
import com.nithingodugu.ecommerce.common.exceptions.InvalidProductException;
import com.nithingodugu.ecommerce.common.exceptions.OutOfStockException;
import com.nithingodugu.ecommerce.orderservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.orderservice.domain.entity.Order;
import com.nithingodugu.ecommerce.orderservice.domain.entity.OrderItem;
import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import com.nithingodugu.ecommerce.orderservice.dto.AdminOrderResponse;
import com.nithingodugu.ecommerce.orderservice.dto.AdminOrderSummaryResponse;
import com.nithingodugu.ecommerce.orderservice.dto.CreateOrderRequest;
import com.nithingodugu.ecommerce.orderservice.dto.OrderItemRequest;
import com.nithingodugu.ecommerce.orderservice.dto.OrderItemResponse;
import com.nithingodugu.ecommerce.orderservice.dto.OrderResponse;
import com.nithingodugu.ecommerce.orderservice.exceptions.OrderNotFoundException;
import com.nithingodugu.ecommerce.orderservice.exceptions.ServiceUnavailableException;
import com.nithingodugu.ecommerce.orderservice.kafka.KafkaTopics;
import com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.orderservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.orderservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.orderservice.repository.OrderRepository;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
import io.opentelemetry.api.trace.Span;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final int MAX_ITEM_QUANTITY = 10000;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "orderId", "createdAt", "updatedAt", "totalAmount", "orderStatus");

    private final OrderRepository orders;
    private final OutboxEventRepository outbox;
    private final RemoteOperations remote;
    private final ObjectMapper mapper;
    private final PlatformTransactionManager transactionManager;
    private final TransactionLocks locks;

    @Override
    public OrderResponse createOrder(String userId, CreateOrderRequest request) {
        if (userId == null || userId.isBlank() || request == null
                || request.items() == null || request.items().isEmpty() || request.items().size() > 100) {
            throw new IllegalArgumentException("Missing or invalid order details");
        }

        Map<String, Integer> quantities = new TreeMap<>();
        for (OrderItemRequest item : request.items()) {
            if (item == null || item.productId() == null || item.productId().isBlank()
                    || item.quantity() == null || item.quantity() < 1 || item.quantity() > MAX_ITEM_QUANTITY) {
                throw new IllegalArgumentException("Invalid order item");
            }
            quantities.merge(item.productId().trim(), item.quantity(), (a, b) -> {
                long sum = (long) a + (long) b;
                if (sum > MAX_ITEM_QUANTITY) {
                    throw new IllegalArgumentException("Item quantity cannot exceed " + MAX_ITEM_QUANTITY);
                }
                return (int) sum;
            });
        }

        String key = (request.idempotencyKey() == null || request.idempotencyKey().isBlank())
                ? UUID.randomUUID().toString()
                : request.idempotencyKey().trim();
        String orderId = "ORD-" + UUID.nameUUIDFromBytes((userId + ":" + key).getBytes(StandardCharsets.UTF_8));
        String address = request.address() == null ? null : json(request.address());
        String hash = quantities + "|" + Objects.toString(address, "");

        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        // Fast-path idempotency check before calling downstream pricing service.
        OrderResponse existingReady = tx.execute(status -> {
            Optional<Order> existing = orders.findByOrderId(orderId);
            if (existing.isEmpty()) {
                return null;
            }
            Order order = existing.get();
            if (!Objects.equals(order.getRequestHash(), hash)) {
                throw new IllegalStateException("Idempotency key reused for different order");
            }
            return order.getOrderStatus() == OrderStatus.CREATED ? null : response(order);
        });
        if (existingReady != null) {
            return existingReady;
        }

        // Fetch authoritative pricing outside DB transaction to avoid holding connections across HTTP calls.
        ProductsPricingResponse pricing = remote.getPricing(new ProductsPricingRequest(
                quantities.entrySet().stream()
                        .map(entry -> new ProductPricingItem(entry.getKey(), entry.getValue()))
                        .toList()
        ));
        if (pricing == null || pricing.status() == ProductsPricingStatus.FAILED) {
            throw new ServiceUnavailableException(
                    pricing == null ? "Product service unavailable" : pricing.message()
            );
        }
        if (pricing.status() != ProductsPricingStatus.VERIFIED) {
            throw new InvalidProductException(pricing.message());
        }

        // Phase 1: persist durable CREATED intent before reserving stock.
        OrderStatus intentStatus = tx.execute(status -> {
            locks.lock("order:" + orderId);
            Optional<Order> previous = orders.findByOrderId(orderId);
            if (previous.isPresent()) {
                Order existing = previous.get();
                if (!Objects.equals(existing.getRequestHash(), hash)) {
                    throw new IllegalStateException("Idempotency key reused for different order");
                }
                return existing.getOrderStatus();
            }

            Order order = new Order();
            order.setOrderId(orderId);
            order.setUserId(userId);
            order.setRequestHash(hash);
            order.setDeliveryAddress(address);
            order.setTotalAmount(pricing.totalAmount());
            order.setOrderStatus(OrderStatus.CREATED);

            pricing.items().forEach(product -> {
                OrderItem item = new OrderItem();
                item.setProductId(product.productId());
                item.setProductName(product.name());
                item.setPrice(product.unitPrice());
                item.setQuantity(product.quantity());
                order.addOrderItem(item);
            });

            orders.save(order);
            return order.getOrderStatus();
        });

        if (intentStatus != OrderStatus.CREATED) {
            return tx.execute(status -> response(require(orderId)));
        }

        // Phase 2: reserve inventory outside DB transaction using stable orderId as idempotency key.
        InventoryReservationResponse reservation = remote.reserveInventory(new InventoryReservationRequest(
                orderId,
                quantities.entrySet().stream()
                        .map(entry -> new InventoryReservationItem(entry.getKey(), entry.getValue()))
                        .toList()
        ));
        if (reservation == null || reservation.status() == InventoryReservationResult.FAILED) {
            throw new ServiceUnavailableException(
                    reservation == null ? "Inventory service unavailable" : reservation.message()
            );
        }
        if (reservation.status() == InventoryReservationResult.OUT_OF_STOCK) {
            throw new OutOfStockException(reservation.message());
        }
        if (reservation.status() != InventoryReservationResult.SUCCESS) {
            throw new IllegalStateException(reservation.message());
        }

        // Phase 3: commit CREATED -> PENDING transition.
        return tx.execute(status -> {
            locks.lock("order:" + orderId);
            Order order = require(orderId);
            if (order.getOrderStatus() == OrderStatus.CREATED) {
                order.setOrderStatus(OrderStatus.PENDING);
                orders.save(order);
                log.info("Order moved to PENDING",
                        kv("orderId", orderId),
                        kv("userId", userId),
                        kv("totalAmount", order.getTotalAmount()));
            }
            return response(order);
        });
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(String userId, String orderId) {
        locks.lock("order:" + orderId);
        Order order = owned(userId, orderId);
        if (order.getOrderStatus() == OrderStatus.CANCELLED || order.getOrderStatus() == OrderStatus.FAILED) {
            return response(order);
        }

        boolean hadPaymentExposure = order.getOrderStatus() == OrderStatus.CONFIRMED
                || order.getOrderStatus() == OrderStatus.PENDING;
        order.setOrderStatus(OrderStatus.CANCELLED);
        orders.save(order);
        cancelEvent(order, KafkaTopics.ORDER_CANCELLED, hadPaymentExposure ? order.getTotalAmount() : BigDecimal.ZERO);

        log.info("Order cancelled", kv("orderId", orderId), kv("userId", userId));
        return response(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrder(String userId, String orderId) {
        return response(owned(userId, orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(String userId) {
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::response)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminOrderResponse> getAdminOrders(OrderStatus status, String search, Pageable pageable) {
        validateSort(pageable);
        String pattern = buildLikePattern(search);
        return orders.findAdminOrders(status, pattern, pageable)
                .map(this::adminResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminOrderResponse getAdminOrder(String orderId) {
        return adminResponse(require(orderId));
    }

    @Override
    @Transactional
    public AdminOrderResponse cancelOrderAsAdmin(String orderId) {
        locks.lock("order:" + orderId);
        Order order = require(orderId);
        if (order.getOrderStatus() == OrderStatus.CANCELLED || order.getOrderStatus() == OrderStatus.FAILED) {
            return adminResponse(order);
        }

        boolean hadPaymentExposure = order.getOrderStatus() == OrderStatus.CONFIRMED
                || order.getOrderStatus() == OrderStatus.PENDING;
        order.setOrderStatus(OrderStatus.CANCELLED);
        orders.save(order);
        cancelEvent(order, KafkaTopics.ORDER_CANCELLED, hadPaymentExposure ? order.getTotalAmount() : BigDecimal.ZERO);

        log.info("Order cancelled by admin", kv("orderId", orderId), kv("userId", order.getUserId()));
        return adminResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminOrderSummaryResponse getAdminOrderSummary() {
        long created = orders.countByOrderStatus(OrderStatus.CREATED);
        long pending = orders.countByOrderStatus(OrderStatus.PENDING);
        long confirmed = orders.countByOrderStatus(OrderStatus.CONFIRMED);
        long cancelled = orders.countByOrderStatus(OrderStatus.CANCELLED);
        long failed = orders.countByOrderStatus(OrderStatus.FAILED);
        long total = created + pending + confirmed + cancelled + failed;
        BigDecimal revenue = Optional.ofNullable(orders.sumConfirmedRevenue()).orElse(BigDecimal.ZERO);
        return new AdminOrderSummaryResponse(total, created, pending, confirmed, cancelled, failed, revenue);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderDetailsResponse getInternalOrderDetails(String userId, String orderId) {
        Order order = orders.findByOrderIdAndUserId(orderId, userId).orElse(null);
        if (order == null) {
            return new OrderDetailsResponse(OrderDetailsStatus.INVALID, "Invalid order", null, null);
        }
        return new OrderDetailsResponse(
                OrderDetailsStatus.SUCCESS,
                order.getOrderStatus().name(),
                order.getTotalAmount(),
                order.getOrderStatus().name()
        );
    }

    @Override
    @Transactional
    public void processPaymentSuccessOrder(String orderId) {
        locks.lock("order:" + orderId);
        Order order = require(orderId);
        if (order.getOrderStatus() == OrderStatus.CONFIRMED) {
            return;
        }
        if (order.getOrderStatus() != OrderStatus.PENDING) {
            log.warn("Late payment arrived for non-pending order, emitting compensation",
                    kv("orderId", orderId),
                    kv("status", order.getOrderStatus()));
            cancelEvent(order, KafkaTopics.ORDER_CANCELLED, order.getTotalAmount());
            return;
        }
        order.setOrderStatus(OrderStatus.CONFIRMED);
        orders.save(order);
        saveOutboxEvent(orderId, KafkaTopics.ORDER_CONFIRMED, new OrderConfirmedEvent(orderId));
        log.info("Order confirmed", kv("orderId", orderId));
    }

    @Override
    @Transactional
    public void processPaymentFailedOrder(String orderId) {
        locks.lock("order:" + orderId);
        Order order = require(orderId);
        if (order.getOrderStatus() != OrderStatus.PENDING && order.getOrderStatus() != OrderStatus.CREATED) {
            return;
        }
        order.setOrderStatus(OrderStatus.FAILED);
        orders.save(order);
        cancelEvent(order, KafkaTopics.ORDER_FAILED, BigDecimal.ZERO);
        log.info("Order marked FAILED", kv("orderId", orderId));
    }

    private Order require(String id) {
        return orders.findByOrderId(id)
                .orElseThrow(() -> new OrderNotFoundException("Order not found"));
    }

    private Order owned(String userId, String orderId) {
        return orders.findByOrderIdAndUserId(orderId, userId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found"));
    }

    private void cancelEvent(Order order, String topic, BigDecimal amountPaid) {
        OrderCancelledEvent event = new OrderCancelledEvent();
        event.setOrderId(order.getOrderId());
        event.setAmountPaid(amountPaid);
        event.setItems(order.getOrderItems().stream()
                .map(i -> new OrderItemEvent(i.getProductId(), i.getQuantity()))
                .toList());
        saveOutboxEvent(order.getOrderId(), topic, event);
    }

    private void saveOutboxEvent(String orderId, String topic, Object body) {
        OutboxEvent event = new OutboxEvent();
        event.setEventId(UUID.randomUUID().toString());
        event.setAggregateType("Order");
        event.setAggregateId(orderId);
        event.setTopic(topic);
        event.setPayload(json(body));
        event.setStatus(OutboxStatus.PENDING);
        event.setRequestId(MDC.get("requestId"));

        var currentSpan = Span.current().getSpanContext();
        if (currentSpan.isValid()) {
            event.setOriginalTraceId(currentSpan.getTraceId());
            event.setOriginalSpanId(currentSpan.getSpanId());
        }

        outbox.save(event);
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Cannot serialize order payload", ex);
        }
    }

    private OrderResponse response(Order order) {
        return new OrderResponse(
                order.getOrderId(),
                order.getOrderStatus().name(),
                order.getTotalAmount(),
                order.getOrderItems().stream()
                        .map(i -> new OrderItemResponse(
                                i.getProductId(),
                                i.getProductName(),
                                i.getPrice(),
                                i.getQuantity()
                        ))
                        .toList(),
                order.getCreatedAt(),
                order.getDeliveryAddress()
        );
    }

    private AdminOrderResponse adminResponse(Order order) {
        return new AdminOrderResponse(
                order.getOrderId(),
                order.getUserId(),
                order.getOrderStatus().name(),
                order.getTotalAmount(),
                order.getOrderItems().stream()
                        .map(i -> new OrderItemResponse(
                                i.getProductId(),
                                i.getProductName(),
                                i.getPrice(),
                                i.getQuantity()
                        ))
                        .toList(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getDeliveryAddress()
        );
    }

    private void validateSort(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort field: " + order.getProperty());
            }
        });
    }

    private String buildLikePattern(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String escaped = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
