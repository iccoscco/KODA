package com.yisus.store_backend.cliente.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Cliente registrado con el resumen de sus compras en su sede. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClienteDTO {
    private Long id;
    private Long sedeId;
    private String sedeNombre;
    /** Catálogo 06 SUNAT: 1 DNI, 4 carnet de extranjería, 6 RUC, 7 pasaporte. */
    private String docType;
    private String numero;
    private String nombre;
    private String email;
    private String telefono;
    private String telefono2;
    private String direccion;
    private String notas;
    /** Comprobantes vigentes (sin anulados). */
    private long compras;
    private long anulados;
    private BigDecimal total;
    private LocalDateTime ultimaCompra;
    private LocalDateTime createdAt;
}
