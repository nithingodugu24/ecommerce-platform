package com.nithingodugu.ecommerce.inventoryservice.repository;

import com.nithingodugu.ecommerce.inventoryservice.domain.entity.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {


    @Query("SELECT p FROM Inventory p WHERE p.productId = :productId AND status = 'ACTIVE'")
    Optional<Inventory> findByProductId(String productId);

    @Modifying
    @Query("""
    UPDATE Inventory i
    SET i.availableQuantity = i.availableQuantity - :qty,
        i.reservedQuantity = i.reservedQuantity + :qty
    WHERE i.productId = :productId
    AND status = 'ACTIVE'
    AND i.availableQuantity >= :qty
    """)
    Integer reserveStock(String productId, Integer qty);

    @Modifying
    @Query("""
    UPDATE Inventory i
    SET i.reservedQuantity = i.reservedQuantity - :qty,
        i.availableQuantity = i.availableQuantity + :qty
    WHERE i.productId = :productId AND i.reservedQuantity >= :qty
        """)
    int releaseStock(String productId, Integer qty);

    boolean existsByProductId(String productId);
    @Query("select i from Inventory i where i.productId=:productId")
    Optional<Inventory> findAnyByProductId(String productId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inventory i where i.productId=:productId")
    Optional<Inventory> findForUpdate(String productId);
    @Modifying
    @Query("update Inventory i set i.reservedQuantity=i.reservedQuantity-:qty where i.productId=:productId and i.reservedQuantity>=:qty")
    int consumeStock(String productId,Integer qty);
    @Modifying
    @Query("update Inventory i set i.availableQuantity=i.availableQuantity+:qty where i.productId=:productId")
    int returnSoldStock(String productId,Integer qty);
    List<Inventory> findAllByProductIdIn(List<String> productIds);
}
