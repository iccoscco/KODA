import { ApiService } from "@/shared/services/api.service";
import type { Sede, SedeRequest } from "../types/sedesTypes";

export const SedeService = {
    /** Superadmin: todas. Usuario de sede: solo la suya. */
    list: async (): Promise<Sede[]> => {
        const res = await ApiService.get<Sede[]>("/sedes");
        return res.data;
    },
    create: async (body: SedeRequest): Promise<Sede> => {
        const res = await ApiService.post<Sede>("/sedes", body);
        return res.data;
    },
    update: async (id: number, body: SedeRequest): Promise<Sede> => {
        const res = await ApiService.put<Sede>(`/sedes/${id}`, body);
        return res.data;
    },
    setActive: async (id: number, isActive: boolean): Promise<Sede> => {
        const res = await ApiService.patch<Sede>(`/sedes/${id}/status`, { isActive });
        return res.data;
    },
};
