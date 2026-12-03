import api from "@/lib/axios";

export interface EdgeStatus {
    registered: boolean;
    nodeId: number | null;
    sedeId: number | null;
    cashRegisterId: number | null;
    cloudUrl: string | null;
    online: boolean;
    pending: number;
    lastPushAt: string | null;
    lastPullAt: string | null;
    lastError: string | null;
}

export interface CashRegisterOption {
    id: number;
    name: string;
    sedeId: number;
    sedeNombre: string;
    vinculada: boolean;
}

export interface SetupCredentials {
    cloudUrl: string;
    email: string;
    password: string;
}

/** Endpoints locales de la caja instalada (backend en la misma PC). */
export const EdgeService = {
    async status(): Promise<EdgeStatus> {
        const { data } = await api.get<EdgeStatus>("/edge/status");
        return data;
    },

    async cashRegisters(c: SetupCredentials): Promise<CashRegisterOption[]> {
        const { data } = await api.post<CashRegisterOption[]>("/edge/setup/cash-registers", c);
        return data;
    },

    async setup(c: SetupCredentials, cashRegisterId: number, deviceName: string, replace: boolean): Promise<EdgeStatus> {
        const { data } = await api.post<EdgeStatus>("/edge/setup", { ...c, cashRegisterId, deviceName, replace });
        return data;
    },

    async syncNow(): Promise<EdgeStatus> {
        const { data } = await api.post<EdgeStatus>("/edge/sync-now");
        return data;
    },
};

/** Mensaje legible de un error de axios. */
export function edgeErrorMessage(e: unknown): string {
    const err = e as { response?: { data?: { message?: string } }; message?: string };
    return err?.response?.data?.message ?? err?.message ?? "Error inesperado";
}
