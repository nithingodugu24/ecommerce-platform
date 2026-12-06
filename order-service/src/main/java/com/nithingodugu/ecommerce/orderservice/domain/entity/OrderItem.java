package com.nithingodugu.ecommerce.orderservice.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

@Entity
@Table(name = "order_items")
@AllArgsConstructor
@NoArgsConstructor
@Data
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String productId;

    private String productName;

    @Column(precision=19, scale=2)
    private java.math.BigDecimal price;

    private Integer quantity;

    @ManyToOne
    @ToString.Exclude
    @JoinColumn(name = "order_id")
    private Order order;

}
