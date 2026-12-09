package com.nithingodugu.ecommerce.productservice.repository;

import com.nithingodugu.ecommerce.productservice.domain.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Query("""
            select p from Product p
            where p.active = true
              and (:category = '' or lower(p.category) = lower(:category))
              and (:namePattern = '' or lower(p.name) like :namePattern escape '\\')
            """)
    Page<Product> findPublic(
            @Param("category") String category,
            @Param("namePattern") String namePattern,
            Pageable pageable
    );

    @Query("""
            select p from Product p
            where (:active is null or p.active = :active)
              and (:category = '' or lower(p.category) = lower(:category))
              and (:searchPattern = '' or lower(p.name) like :searchPattern escape '\\'
                   or lower(p.productId) like :searchPattern escape '\\')
            """)
    Page<Product> findAdmin(
            @Param("category") String category,
            @Param("searchPattern") String searchPattern,
            @Param("active") Boolean active,
            Pageable pageable
    );

    Optional<Product> findByProductId(String productId);

    List<Product> findByProductIdIn(Set<String> productIds);
}
