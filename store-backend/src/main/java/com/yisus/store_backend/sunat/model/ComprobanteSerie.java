package com.yisus.store_backend.sunat.model;

import jakarta.persistence.*;
import lombok.*;

/** Contador de correlativos por tipo y serie. */
@Entity
@Table(name = "comprobante_series", uniqueConstraints = @UniqueConstraint(columnNames = {"tipo_doc", "serie"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComprobanteSerie {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_doc", nullable = false, length = 20)
    private DocumentType tipoDoc;

    @Column(nullable = false, length = 4)
    private String serie;

    /** Último correlativo emitido. */
    @Column(name = "ultimo_numero", nullable = false)
    private Integer ultimoNumero;
}
