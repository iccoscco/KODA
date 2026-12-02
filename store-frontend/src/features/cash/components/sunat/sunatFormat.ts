import type { EnvioStatus, EnvioType } from "../../services/comprobante.service";

export const currency = (v: number | null | undefined) =>
    new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" }).format(v ?? 0);

/** "2026-12-01" -> "01/12/2026" (fechas sin hora, sin conversión de zona). */
export const fmtDay = (iso: string | null | undefined) => {
    if (!iso) return "—";
    const [y, m, d] = iso.slice(0, 10).split("-");
    return `${d}/${m}/${y}`;
};

export const ENVIO_TIPO_LABEL: Record<EnvioType, string> = {
    RESUMEN: "Resumen diario",
    ANULACION_BOLETAS: "Anulación de boletas",
    BAJA: "Baja de facturas",
};

export const ENVIO_ESTADO_COLOR: Record<EnvioStatus, "info" | "success" | "error"> = {
    ENVIADO: "info",
    ACEPTADO: "success",
    RECHAZADO: "error",
};

export const DOC_TIPO_CLIENTE: Record<string, string> = {
    "1": "DNI",
    "4": "C.E.",
    "6": "RUC",
    "7": "Pasaporte",
    "0": "—",
};
