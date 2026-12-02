package com.yisus.store_backend.sede.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SedeDTO {
    private Long id;
    private String nombre;
    private String direccion;
    private String telefono;
    private String codigoEstablecimiento;
    /** Cajas (puntos de emisión) de la sede. */
    private Long cajas;
    private Boolean isActive;
    /** Usuarios activos asignados. */
    private Long usuarios;
    private LocalDateTime createdAt;
}
