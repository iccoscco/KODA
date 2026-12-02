package com.yisus.store_backend.cliente.model;

import com.yisus.store_backend.sede.model.Sede;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Cliente registrado de una sede. Se crea solo al vender con documento (o a mano desde el panel)
 * y es lo primero que consulta el buscador de DNI/RUC de la venta.
 */
@Entity
@Table(name = "clientes", uniqueConstraints = @UniqueConstraint(
        name = "ux_clientes_sede_doc", columnNames = {"sede_id", "doc_type", "numero"}))
@Filter(name = Sede.FILTER, condition = Sede.CONDITION)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sede_id", nullable = false)
    private Sede sede;

    /** Catálogo 06 SUNAT: 1 DNI, 4 carnet de extranjería, 6 RUC, 7 pasaporte. */
    @Column(name = "doc_type", nullable = false, length = 2)
    private String docType;

    @Column(nullable = false, length = 20)
    private String numero;

    /** Nombre completo o razón social. */
    @Column(nullable = false)
    private String nombre;

    private String email;

    @Column(length = 30)
    private String telefono;

    /** Segundo número (WhatsApp, trabajo...). */
    @Column(length = 30)
    private String telefono2;

    private String direccion;

    @Column(length = 1000)
    private String notas;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
