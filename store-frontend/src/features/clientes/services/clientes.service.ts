import { ApiService } from "@/shared/services/api.service";
import type { ComprobanteStatus, DocumentType } from "@/features/cash/types/salesTypes";

/** Cliente registrado de una sede (se crea solo al vender con documento o a mano). */
export interface Cliente {
    id: number;
    sedeId: number;
    sedeNombre: string;
    /** Catálogo 06 SUNAT: 1 DNI, 4 carnet de extranjería, 6 RUC, 7 pasaporte. */
    docType: string;
    numero: string;
    nombre: string;
    email?: string | null;
    telefono?: string | null;
    telefono2?: string | null;
    direccion?: string | null;
    notas?: string | null;
    /** Comprobantes vigentes. */
    compras: number;
    anulados: number;
    total: number;
    ultimaCompra?: string | null;
    createdAt: string;
}

export interface ClienteRequest {
    /** Solo al crear. */
    docType?: string;
    /** Solo al crear. */
    numero?: string;
    nombre: string;
    email?: string;
    telefono?: string;
    telefono2?: string;
    direccion?: string;
    notas?: string;
}

export interface ClienteCompra {
    comprobanteId: number;
    orderId: number;
    tipoDoc: DocumentType;
    numero: string;
    estado: ComprobanteStatus;
    fecha: string;
    total: number;
    sedeNombre: string | null;
    vendedor: string | null;
    items: { producto: string; cantidad: number; precioUnitario: number; total: number }[];
}

export interface ProductoComprado {
    productId: number | null;
    producto: string;
    cantidad: number;
    total: number;
    veces: number;
    ultimaCompra: string;
}

export interface ClienteHistorial {
    cliente: Cliente;
    ticketPromedio: number;
    compras: ClienteCompra[];
    productos: ProductoComprado[];
}

export const ClientesService = {
    list: async (search?: string): Promise<Cliente[]> => {
        const res = await ApiService.get<Cliente[]>("/clientes", { params: search ? { search } : undefined });
        return res.data;
    },
    create: async (body: ClienteRequest): Promise<Cliente> => {
        const res = await ApiService.post<Cliente>("/clientes", body);
        return res.data;
    },
    update: async (id: number, body: ClienteRequest): Promise<Cliente> => {
        const res = await ApiService.put<Cliente>(`/clientes/${id}`, body);
        return res.data;
    },
    historial: async (id: number): Promise<ClienteHistorial> => {
        const res = await ApiService.get<ClienteHistorial>(`/clientes/${id}/historial`);
        return res.data;
    },
};

export const DOC_TYPE_LABEL: Record<string, string> = {
    "1": "DNI",
    "4": "C.E.",
    "6": "RUC",
    "7": "Pasaporte",
};

/** Mensaje del backend o texto por defecto. */
export function apiError(err: unknown, fallback: string): string {
    const data = (err as { response?: { data?: { message?: unknown } } })?.response?.data;
    return typeof data?.message === "string" && data.message.trim() ? data.message : fallback;
}
