package com.nithingodugu.ecommerce.inventoryservice.repository;

import com.nithingodugu.ecommerce.inventoryservice.domain.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @Query("SELECT i FROM Inventory i WHERE i.productId = :productId AND i.status = 'ACTIVE'")
    Optional<Inventory> findByProductId(@Param("productId") String productId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Inventory i
            SET i.availableQuantity = i.availableQuantity - :qty,
                i.reservedQuantity = i.reservedQuantity + :qty
            WHERE i.productId = :productId
              AND i.status = 'ACTIVE'
              AND i.availableQuantity >= :qty
            """)
    Integer reserveStock(@Param("productId") String productId, @Param("qty") Integer qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Inventory i
            SET i.reservedQuantity = i.reservedQuantity - :qty,
                i.availableQuantity = i.availableQuantity + :qty
            WHERE i.productId = :productId
              AND i.reservedQuantity >= :qty
            """)
    int releaseStock(@Param("productId") String productId, @Param("qty") Integer qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Inventory i
            SET i.reservedQuantity = i.reservedQuantity - :qty
            WHERE i.productId = :productId
              AND i.reservedQuantity >= :qty
            """)
    int consumeStock(@Param("productId") String productId, @Param("qty") Integer qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Inventory i
            SET i.availableQuantity = i.availableQuantity + :qty
            WHERE i.productId = :productId
            """)
    int returnSoldStock(@Param("productId") String productId, @Param("qty") Integer qty);

    boolean existsByProductId(String productId);

    @Query("select i from Inventory i where i.productId = :productId")
    Optional<Inventory> findAnyByProductId(@Param("productId") String productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inventory i where i.productId = :productId")
    Optional<Inventory> findForUpdate(@Param("productId") String productId);

    List<Inventory> findAllByProductIdIn(List<String> productIds);
}
