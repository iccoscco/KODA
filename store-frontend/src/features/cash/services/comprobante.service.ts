import { ApiService } from "@/shared/services/api.service";
import type { Comprobante, ComprobanteStatus, DocumentType } from "../types/salesTypes";

export interface ComprobantePending {
    boletasPendientes: number;
    facturasPendientes: number;
    rechazados: number;
    esperandoSunat: number;
}

export type SummaryOutcome =
    | "ACEPTADO" | "ENVIADO" | "RECHAZADO" | "REINTENTAR" | "SIN_BOLETAS" | "BLOQUEADO" | "SIN_TICKET";

/** Resultado de enviar un resumen. ENVIADO = SUNAT lo recibió pero aún no responde. */
export interface DailySummaryResult {
    boletasEnviadas: number;
    estado: SummaryOutcome;
    mensaje: string;
    /** Resumen creado (para abrir su detalle). */
    envioId?: number | null;
}

export type EnvioType = "RESUMEN" | "ANULACION_BOLETAS" | "BAJA";
export type EnvioStatus = "ENVIADO" | "ACEPTADO" | "RECHAZADO";

/** Resumen diario (RC) o comunicación de baja (RA). */
export interface SunatEnvio {
    id: number;
    tipo: EnvioType;
    sedeId?: number | null;
    sedeNombre?: string | null;
    nombre: string | null;
    /** Fecha de emisión de los comprobantes informados (yyyy-MM-dd). */
    fechaGeneracion: string | null;
    fechaEnvio: string;
    correlativo: number;
    ticket: string | null;
    estado: EnvioStatus;
    codigoSunat: string | null;
    descripcionSunat: string | null;
    tieneXml: boolean;
    tieneCdr: boolean;
    cantidad: number;
    createdAt: string;
    comprobantes?: Comprobante[];
    total?: number;
}

/** Boletas pendientes de resumen de un día y una sede. */
export interface PendingDay {
    sedeId: number | null;
    sedeNombre: string | null;
    fecha: string;
    cantidad: number;
    total: number;
    puedeEnviar: boolean;
    enEsteEnvio: number;
    boletas: Comprobante[];
}

export const ComprobanteService = {
    list: async (params: { tipo?: DocumentType; estado?: ComprobanteStatus; limit?: number } = {}): Promise<Comprobante[]> => {
        const res = await ApiService.get<Comprobante[]>("/comprobantes", { params });
        return res.data;
    },

    pending: async (): Promise<ComprobantePending> => {
        const res = await ApiService.get<ComprobantePending>("/comprobantes/pendientes");
        return res.data;
    },

    /** Envía las boletas pendientes de una fecha (o todas si no se indica), y consulta el ticket. */
    sendDailySummary: async (fecha?: string, sedeId?: number | null): Promise<DailySummaryResult> => {
        // Envío + consulta del ticket (como jyza): damos margen amplio a esta llamada.
        const res = await ApiService.post<DailySummaryResult>("/comprobantes/resumen-diario", undefined, {
            params: fecha ? { fecha, ...(sedeId != null ? { sedeId } : {}) } : undefined,
            timeout: 120_000,
        });
        return res.data;
    },

    pendingByDay: async (): Promise<PendingDay[]> => {
        const res = await ApiService.get<PendingDay[]>("/comprobantes/resumen-diario/pendientes");
        return res.data;
    },

    summaries: async (): Promise<SunatEnvio[]> => {
        const res = await ApiService.get<SunatEnvio[]>("/comprobantes/resumenes");
        return res.data;
    },

    summary: async (id: number): Promise<SunatEnvio> => {
        const res = await ApiService.get<SunatEnvio>(`/comprobantes/resumenes/${id}`);
        return res.data;
    },

    /** Consulta el CDR de un resumen en SUNAT (se puede repetir sin riesgo). */
    checkSummary: async (id: number): Promise<{ estado: SummaryOutcome; mensaje: string; resumen: SunatEnvio }> => {
        const res = await ApiService.post<{ estado: SummaryOutcome; mensaje: string; resumen: SunatEnvio }>(
            `/comprobantes/resumenes/${id}/consultar`, undefined, { timeout: 120_000 });
        return res.data;
    },

    downloadSummary: async (id: number, kind: "xml" | "cdr", fileName: string): Promise<void> => {
        const res = await ApiService.get<Blob>(`/comprobantes/resumenes/${id}/${kind}`, { responseType: "blob" });
        saveBlob(res.data, fileName);
    },

    /** Pregunta a SUNAT por los resúmenes y bajas que esperan respuesta. */
    refreshFromSunat: async (): Promise<void> => {
        await ApiService.post("/comprobantes/consultar-envios", undefined, { timeout: 300_000 });
    },

    /** Reintenta el envío de una factura pendiente o rechazada. */
    resendInvoice: async (id: number): Promise<Comprobante> => {
        const res = await ApiService.post<Comprobante>(`/comprobantes/${id}/emitir`, undefined, { timeout: 120_000 });
        return res.data;
    },

    /** Descarga el XML o el CDR (requiere sesión, por eso no es un enlace directo). */
    download: async (id: number, kind: "xml" | "cdr", fileName: string): Promise<void> => {
        const res = await ApiService.get<Blob>(`/comprobantes/${id}/${kind}`, { responseType: "blob" });
        saveBlob(res.data, fileName);
    },
};

function saveBlob(blob: Blob, fileName: string) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
}
