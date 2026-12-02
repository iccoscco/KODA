import type { ComprobanteStatus, DocumentType } from "../types/salesTypes";

export const DOC_LABEL: Record<DocumentType, string> = {
    RECIBO: "Recibo",
    BOLETA: "Boleta",
    FACTURA: "Factura",
};

export const COMPROBANTE_LABEL: Record<ComprobanteStatus, string> = {
    RECIBO_INTERNO: "Sin SUNAT",
    PENDIENTE_SUNAT: "Pendiente de envío a SUNAT",
    PENDIENTE_RESUMEN: "En espera del resumen diario",
    ENVIADO_RESUMEN: "Enviado, esperando respuesta",
    ACEPTADO: "Aceptado por SUNAT",
    RECHAZADO: "Rechazado por SUNAT",
    ANULACION_PENDIENTE: "Anulación en proceso",
    ANULACION_RECHAZADA: "Anulación rechazada",
    ANULADO: "Anulado",
};

export const COMPROBANTE_COLOR: Record<ComprobanteStatus, "default" | "success" | "warning" | "error" | "info"> = {
    RECIBO_INTERNO: "default",
    PENDIENTE_SUNAT: "warning",
    PENDIENTE_RESUMEN: "info",
    ENVIADO_RESUMEN: "info",
    ACEPTADO: "success",
    RECHAZADO: "error",
    ANULACION_PENDIENTE: "warning",
    ANULACION_RECHAZADA: "error",
    ANULADO: "default",
};
