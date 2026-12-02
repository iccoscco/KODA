package com.yisus.store_backend.sunat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Boletas pendientes de resumen de un día (vista previa antes de enviar, como en jyza). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingDayDTO {
    private Long sedeId;
    private String sedeNombre;
    private LocalDate fecha;
    private int cantidad;
    private BigDecimal total;
    /** Solo la fecha más antigua de cada sede se puede enviar: van en orden. */
    private boolean puedeEnviar;
    /** Un resumen lleva hasta 100 boletas: las demás salen en el siguiente envío de la misma fecha. */
    private int enEsteEnvio;
    private List<ComprobanteDTO> boletas;
}
