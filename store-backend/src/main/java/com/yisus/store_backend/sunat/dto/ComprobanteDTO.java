package com.yisus.store_backend.sunat.dto;

import com.yisus.store_backend.sunat.model.ComprobanteStatus;
import com.yisus.store_backend.sunat.model.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComprobanteDTO {
    private Long id;
    private Long orderId;
    private Long sedeId;
    private String sedeNombre;
    private DocumentType tipoDoc;
    private String serie;
    private Integer correlativo;
    /** Serie-correlativo con 8 dígitos (F001-00000001). */
    private String numero;
    private ComprobanteStatus estado;
    private String clienteTipoDoc;
    private String clienteNumero;
    private String clienteNombre;
    private LocalDate fechaEmision;
    private BigDecimal subtotal;
    private BigDecimal igv;
    private BigDecimal total;
    private String codigoSunat;
    private String descripcionSunat;
    private String hashXml;
    private boolean tieneXml;
    private boolean tieneCdr;
    private LocalDateTime enviadoSunatAt;
    private LocalDateTime createdAt;
}
