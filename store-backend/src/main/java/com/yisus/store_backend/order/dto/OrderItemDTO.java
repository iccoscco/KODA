package com.yisus.store_backend.order.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderItemDTO {
    private Long id;
    private Long orderId;
    private Long productId;
    private String productName;
    /** Ruta relativa de imagen (ej. /uploads/products/...), misma convención que en productos. */
    private String imageUrl;
    private Integer quantity;
    private BigDecimal unitPrice;
    private BigDecimal purchasePrice;
    /** true si la ganancia usa costo estimado (catálogo actual o backfill), no el de la venta. */
    private Boolean profitEstimated;
    private BigDecimal totalPrice;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
