package com.yisus.store_backend.sunat.model;

import org.hibernate.annotations.Filter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Envío por lotes a SUNAT (resumen diario, anulación de boletas o baja de facturas). */
@Entity
@Table(name = "sunat_envios", uniqueConstraints = @UniqueConstraint(columnNames = {"grupo", "fecha_envio", "correlativo"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Filter(name = com.yisus.store_backend.sede.model.Sede.FILTER, condition = "(:sedeId = -1 OR sede_id = :sedeId)")
public class SunatEnvio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Sede a la que pertenece. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sede_id")
    private com.yisus.store_backend.sede.model.Sede sede;


    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EnvioType tipo;

    /** RC (resúmenes) o RA (bajas): cada grupo lleva su propio correlativo diario. */
    @Column(nullable = false, length = 2)
    private String grupo;

    @Column(name = "fecha_envio", nullable = false)
    private LocalDate fechaEnvio;

    /** Fecha de emisión de los comprobantes que informa (fecha de generación del resumen/baja). */
    @Column(name = "fecha_generacion")
    private LocalDate fechaGeneracion;

    @Column(nullable = false)
    private Integer correlativo;

    private String nombre;
    private String ticket;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EnvioStatus estado;

    @Column(name = "codigo_sunat", length = 20)
    private String codigoSunat;

    @Column(name = "descripcion_sunat", length = 1000)
    private String descripcionSunat;

    @Column(name = "xml_path")
    private String xmlPath;

    @Column(name = "cdr_path")
    private String cdrPath;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
