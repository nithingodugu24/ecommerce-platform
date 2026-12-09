package com.nithingodugu.ecommerce.inventoryservice.repository;

import com.nithingodugu.ecommerce.inventoryservice.domain.entity.Inventory;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.InventoryStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @Query("""
            select i from Inventory i
            where (:status is null or i.status = :status)
              and (:searchPattern = '' or lower(i.productId) like :searchPattern escape '\\')
              and (:lowStockOnly = false or i.availableQuantity <= :lowStockThreshold)
            """)
    Page<Inventory> findAdminInventory(
            @Param("searchPattern") String searchPattern,
            @Param("status") InventoryStatus status,
            @Param("lowStockOnly") boolean lowStockOnly,
            @Param("lowStockThreshold") int lowStockThreshold,
            Pageable pageable
    );

    long countByStatus(InventoryStatus status);

    long countByStatusAndAvailableQuantity(InventoryStatus status, Integer availableQuantity);

    long countByStatusAndAvailableQuantityGreaterThanAndAvailableQuantityLessThanEqual(
            InventoryStatus status,
            Integer minExclusive,
            Integer maxInclusive
    );

    @Query("select coalesce(sum(i.availableQuantity), 0) from Inventory i where i.status = 'ACTIVE'")
    long sumActiveAvailableQuantity();

    @Query("select coalesce(sum(i.reservedQuantity), 0) from Inventory i where i.status = 'ACTIVE'")
    long sumActiveReservedQuantity();
}
