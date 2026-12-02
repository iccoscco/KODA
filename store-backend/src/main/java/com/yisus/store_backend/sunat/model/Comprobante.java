package com.yisus.store_backend.sunat.model;

import org.hibernate.annotations.Filter;
import com.yisus.store_backend.order.model.Order;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "comprobantes", uniqueConstraints = @UniqueConstraint(columnNames = {"serie", "correlativo"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Filter(name = com.yisus.store_backend.sede.model.Sede.FILTER, condition = "(:sedeId = -1 OR sede_id = :sedeId)")
public class Comprobante {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Sede a la que pertenece. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sede_id")
    private com.yisus.store_backend.sede.model.Sede sede;


    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_doc", nullable = false, length = 20)
    private DocumentType tipoDoc;

    @Column(nullable = false, length = 4)
    private String serie;

    @Column(nullable = false)
    private Integer correlativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComprobanteStatus estado;

    /** Catálogo 06 SUNAT: 0 sin documento, 1 DNI, 4 carnet de extranjería, 6 RUC, 7 pasaporte. */
    @Column(name = "cliente_tipo_doc", length = 2)
    private String clienteTipoDoc;

    @Column(name = "cliente_numero", length = 20)
    private String clienteNumero;

    @Column(name = "cliente_nombre")
    private String clienteNombre;

    @Column(name = "fecha_emision", nullable = false)
    private LocalDate fechaEmision;

    /** Valor de venta (base imponible). */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal igv;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(name = "codigo_sunat", length = 20)
    private String codigoSunat;

    @Column(name = "descripcion_sunat", length = 1000)
    private String descripcionSunat;

    @Column(name = "hash_xml")
    private String hashXml;

    @Column(name = "xml_path")
    private String xmlPath;

    @Column(name = "cdr_path")
    private String cdrPath;

    @Column(name = "enviado_sunat_at")
    private LocalDateTime enviadoSunatAt;

    /** Resumen diario donde se informó la boleta. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "envio_id")
    private SunatEnvio envio;

    /** Resumen de anulación (boleta) o baja (factura). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anulacion_envio_id")
    private SunatEnvio anulacionEnvio;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public String getNumero() {
        return serie + "-" + String.format("%08d", correlativo);
    }
}
