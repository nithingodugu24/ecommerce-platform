package com.nithingodugu.ecommerce.orderservice.repository;

import com.nithingodugu.ecommerce.orderservice.domain.entity.Order;
import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = "orderItems")
    List<Order> findByUserIdOrderByCreatedAtDesc(String userId);

    @EntityGraph(attributePaths = "orderItems")
    Optional<Order> findByOrderIdAndUserId(String orderId, String userId);

    @EntityGraph(attributePaths = "orderItems")
    Optional<Order> findByOrderId(String orderId);

    @Query("""
            select o from Order o
            where (:status is null or o.orderStatus = :status)
              and (:searchPattern = '' or lower(o.orderId) like :searchPattern escape '\\'
                   or lower(o.userId) like :searchPattern escape '\\')
            """)
    Page<Order> findAdminOrders(
            @Param("status") OrderStatus status,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );

    long countByOrderStatus(OrderStatus status);

    @Query("select coalesce(sum(o.totalAmount), 0) from Order o where o.orderStatus = 'CONFIRMED'")
    BigDecimal sumConfirmedRevenue();

    @Query("""
            select o.orderId from Order o
            where o.orderStatus = :status
              and o.createdAt < :cutoff
            order by o.createdAt asc
            """)
    List<String> findExpiredOrderIds(
            @Param("status") OrderStatus status,
            @Param("cutoff") Instant cutoff,
            Pageable pageable
    );
}
