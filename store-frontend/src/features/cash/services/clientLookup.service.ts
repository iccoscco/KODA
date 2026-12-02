import { ApiService } from "@/shared/services/api.service";

/** Resultado del buscador de DNI/RUC (PeruAPI vía backend; la key nunca llega al navegador). */
export interface ClientLookup {
    ok: boolean;
    /** true si se encontró en ventas anteriores (sin consultar PeruAPI). */
    local: boolean;
    /** Si el cliente está registrado en la sede. */
    clienteId?: number;
    email?: string;
    telefono?: string;
    docType: string;
    numero: string;
    nombre?: string;
    direccion?: string;
    estado?: string;
    condicion?: string;
    message?: string;
}

export const ClientLookupService = {
    /** Cualquier documento: primero clientes registrados; DNI/RUC además en PeruAPI (si soloLocal = false). */
    buscar: async (docType: string, numero: string, soloLocal = false): Promise<ClientLookup> => {
        const res = await ApiService.get<ClientLookup>(
            `/clientes/buscar/${encodeURIComponent(docType)}/${encodeURIComponent(numero)}`, { params: { soloLocal } });
        return res.data;
    },

    /**
     * @param soloLocal true = solo ventas anteriores (búsqueda automática al completar los dígitos,
     *                  no gasta consultas de la API); false = también PeruAPI (botón buscar).
     */
    dni: async (dni: string, soloLocal = false): Promise<ClientLookup> => {
        const res = await ApiService.get<ClientLookup>(`/clientes/dni/${dni}`, { params: { soloLocal } });
        return res.data;
    },

    ruc: async (ruc: string, soloLocal = false): Promise<ClientLookup> => {
        const res = await ApiService.get<ClientLookup>(`/clientes/ruc/${ruc}`, { params: { soloLocal } });
        return res.data;
    },
};
