package com.yisus.store_backend.product.model;

import org.hibernate.annotations.Filter;
import com.yisus.store_backend.category.model.Category;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "products", uniqueConstraints = {
        @UniqueConstraint(name = "ux_products_sede_name", columnNames = {"sede_id", "name"}),
        @UniqueConstraint(name = "ux_products_sede_sku", columnNames = {"sede_id", "sku"})})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Filter(name = com.yisus.store_backend.sede.model.Sede.FILTER, condition = "(:sedeId = -1 OR sede_id = :sedeId)")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Sede a la que pertenece. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sede_id")
    private com.yisus.store_backend.sede.model.Sede sede;


    @Column(nullable = false)
    private String name;

    @Column(name = "purchase_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal purchasePrice;

    @Column(name = "sale_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal salePrice;

    @Column(name = "discount_percentage", precision = 5, scale = 2)
    private BigDecimal discountPercentage;

    @Column(name = "discount_start")
    private LocalDateTime discountStart;

    @Column(name = "discount_end")
    private LocalDateTime discountEnd;

    @Column(name = "is_featured")
    private Boolean isFeatured = false;

    @Column(name = "total_sold")
    private Long totalSold = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "min_stock")
    private Integer minStock = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer stock = 0;

    @Column
    private String sku;

    @Column(name = "is_active")
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
