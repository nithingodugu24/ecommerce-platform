package com.nithingodugu.ecommerce.inventoryservice.repository;

import com.nithingodugu.ecommerce.inventoryservice.domain.entity.InventoryReservation;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.ReservationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {

    Optional<InventoryReservation> findByOrderId(String orderId);

    @Query("""
            select r.orderId from InventoryReservation r
            where r.status = :status
              and r.expiresAt < :cutoff
            order by r.expiresAt asc
            """)
    List<String> findExpiredOrderIds(
            @Param("status") ReservationStatus status,
            @Param("cutoff") LocalDateTime cutoff,
            Pageable pageable
    );
}
