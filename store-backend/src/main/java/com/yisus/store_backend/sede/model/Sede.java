package com.yisus.store_backend.sede.model;

import com.yisus.store_backend.sede.context.SedeIdResolver;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Sede (local / establecimiento). Cada sede tiene sus propios productos, categorías, cajas,
 * ventas y comprobantes. Las series SUNAT son de cada caja (punto de emisión); el RUC es uno solo.
 *
 * <p>Aquí se declara el filtro {@code sedeFilter}: siempre activo, su parámetro se resuelve en
 * cada consulta con {@link SedeIdResolver} (-1 = todas las sedes). Las entidades por sede lo
 * aplican con {@code @Filter(name = "sedeFilter", ...)}.
 */
@Entity
@Table(name = "sedes")
@FilterDef(
        name = Sede.FILTER,
        parameters = @ParamDef(name = Sede.PARAM, type = Long.class, resolver = SedeIdResolver.class),
        autoEnabled = true,
        applyToLoadByKey = true)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Sede {

    public static final String FILTER = "sedeFilter";
    public static final String PARAM = "sedeId";
    /** Condición para tablas con columna sede_id. */
    public static final String CONDITION = "(:sedeId = -1 OR sede_id = :sedeId)";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String nombre;

    private String direccion;

    @Column(length = 40)
    private String telefono;

    /** Código de establecimiento anexo SUNAT (4 dígitos; 0000 = domicilio fiscal). */
    @Column(name = "codigo_establecimiento", nullable = false, length = 4)
    @Builder.Default
    private String codigoEstablecimiento = "0000";


    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
