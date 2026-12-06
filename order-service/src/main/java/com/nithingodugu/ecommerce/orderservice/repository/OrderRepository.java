package com.nithingodugu.ecommerce.orderservice.repository;

import com.nithingodugu.ecommerce.orderservice.domain.entity.Order;
import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
