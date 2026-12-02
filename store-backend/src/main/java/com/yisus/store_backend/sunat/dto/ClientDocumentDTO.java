package com.yisus.store_backend.sunat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Datos del cliente para el comprobante (catálogo 06 SUNAT). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientDocumentDTO {
    /** Catálogo 06 SUNAT: "0" sin documento, "1" DNI, "4" carnet de extranjería, "6" RUC, "7" pasaporte. */
    private String docType;
    private String docNumber;
    /** Nombre o razón social. */
    private String name;
}
