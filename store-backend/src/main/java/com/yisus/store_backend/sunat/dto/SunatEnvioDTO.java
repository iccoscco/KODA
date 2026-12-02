package com.yisus.store_backend.sunat.dto;

import com.yisus.store_backend.sunat.model.EnvioStatus;
import com.yisus.store_backend.sunat.model.EnvioType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Resumen diario (RC) o comunicación de baja (RA) enviado a SUNAT. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SunatEnvioDTO {
    private Long id;
    private EnvioType tipo;
    private Long sedeId;
    private String sedeNombre;
    /** Ej. 20000000001-RC-20261201-1 */
    private String nombre;
    /** Fecha de emisión de los comprobantes informados. */
    private LocalDate fechaGeneracion;
    /** Fecha en que se envió a SUNAT. */
    private LocalDate fechaEnvio;
    private Integer correlativo;
    private String ticket;
    private EnvioStatus estado;
    private String codigoSunat;
    private String descripcionSunat;
    private boolean tieneXml;
    private boolean tieneCdr;
    /** Cantidad de comprobantes incluidos. */
    private long cantidad;
    private LocalDateTime createdAt;

    /** Solo en el detalle: comprobantes incluidos y sus totales. */
    private List<ComprobanteDTO> comprobantes;
    private BigDecimal total;
}
