package com.yisus.store_backend.sunat.model;

public enum ComprobanteStatus {
    /** Recibo interno (sin SUNAT). */
    RECIBO_INTERNO,
    /** Factura creada, aún no enviada o con error de comunicación (se reintenta). */
    PENDIENTE_SUNAT,
    /** Boleta a la espera del resumen diario. */
    PENDIENTE_RESUMEN,
    /** Boleta incluida en un resumen enviado, aún sin respuesta (ticket). */
    ENVIADO_RESUMEN,
    ACEPTADO,
    RECHAZADO,
    /** Baja/anulación solicitada a SUNAT, sin respuesta todavía. */
    ANULACION_PENDIENTE,
    /** SUNAT rechazó la anulación: requiere revisión manual. */
    ANULACION_RECHAZADA,
    ANULADO
}
