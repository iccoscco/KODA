package com.yisus.store_backend.sunat.model;

import lombok.Getter;

@Getter
public enum DocumentType {
    /** Nota de venta / recibo interno: nunca va a SUNAT. */
    RECIBO("RI"),
    BOLETA("03"),
    FACTURA("01");

    private final String sunatCode;

    DocumentType(String sunatCode) {
        this.sunatCode = sunatCode;
    }
}
