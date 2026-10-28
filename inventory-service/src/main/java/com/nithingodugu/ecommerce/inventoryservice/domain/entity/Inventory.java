package com.nithingodugu.ecommerce.inventoryservice.domain.entity;

import com.nithingodugu.ecommerce.inventoryservice.domain.enums.InventoryStatus;
import jakarta.persistence.*;
import lombok.Data;

@Entity
@Data
public class Inventory {
    @Version
    private Long version;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String productId;

    @Column(nullable = false)
    private Integer availableQuantity;

    @Column(nullable = false)
    private Integer reservedQuantity = 0;

    @Enumerated(EnumType.STRING)
    private InventoryStatus status = InventoryStatus.ACTIVE;

}
