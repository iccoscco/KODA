import { create } from "zustand";
import { persist, createJSONStorage } from "zustand/middleware";

/**
 * Sede elegida por el SUPERADMIN en el selector de la barra superior.
 * null = "Todas las sedes" (solo consulta; para operar debe elegir una).
 * Los usuarios de sede no usan esto: el backend siempre aplica su propia sede.
 */
interface SedeState {
    selectedSedeId: number | null;
    setSelectedSedeId: (id: number | null) => void;
}

export const useSedeStore = create<SedeState>()(
    persist(
        (set) => ({
            selectedSedeId: null,
            setSelectedSedeId: (id) => set({ selectedSedeId: id }),
        }),
        {
            name: "koda-sede",
            storage: createJSONStorage(() => localStorage),
        },
    ),
);
