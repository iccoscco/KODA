package com.yisus.store_backend.cash.model;

import org.hibernate.annotations.Filter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "cash_register")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Filter(name = com.yisus.store_backend.sede.model.Sede.FILTER, condition = "(:sedeId = -1 OR sede_id = :sedeId)")
public class CashRegister {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Sede a la que pertenece. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sede_id")
    private com.yisus.store_backend.sede.model.Sede sede;


    /** Nombre visible de la caja (ej. Caja 1, Mostrador). */
    @Column(name = "name", length = 120, columnDefinition = "VARCHAR(120)")
    private String name;

    /** Series SUNAT de esta caja (punto de emisión). Únicas en todo el sistema. */
    @Column(name = "serie_boleta", unique = true, length = 4)
    private String serieBoleta;

    @Column(name = "serie_factura", unique = true, length = 4)
    private String serieFactura;

    @Column(name = "serie_recibo", unique = true, length = 4)
    private String serieRecibo;

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal balance = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
