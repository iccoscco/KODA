"use client";

import { useEffect, useState } from "react";
import { Chip, MenuItem, TextField, Tooltip } from "@mui/material";
import StorefrontRoundedIcon from "@mui/icons-material/StorefrontRounded";
import { useAuthStore } from "@/store/auth.store";
import { useSedeStore } from "@/store/sede.store";
import { SedeService } from "../services/sedes.service";
import type { Sede } from "../types/sedesTypes";

const ALL = "all";

/**
 * Barra superior:
 * - SUPERADMIN: selector "Todas las sedes" / una sede (para operar debe elegir una).
 * - Resto de usuarios: indicador de su sede (no pueden cambiarla).
 */
export default function SedeSelector() {
    const user = useAuthStore((s) => s.user);
    const hydrated = useAuthStore((s) => s._hasHydrated);
    const selectedSedeId = useSedeStore((s) => s.selectedSedeId);
    const setSelectedSedeId = useSedeStore((s) => s.setSelectedSedeId);
    const [sedes, setSedes] = useState<Sede[]>([]);

    const isSuperAdmin = !!user?.superAdmin;

    useEffect(() => {
        if (!hydrated || !isSuperAdmin) return;
        SedeService.list()
            .then((list) => {
                setSedes(list);
                // Si la sede guardada ya no existe o se desactivó, volver a "todas".
                if (selectedSedeId != null && !list.some((s) => s.id === selectedSedeId && s.isActive)) {
                    setSelectedSedeId(null);
                }
            })
            .catch(() => setSedes([]));
    }, [hydrated, isSuperAdmin, selectedSedeId, setSelectedSedeId]);

    if (!hydrated || !user) return null;

    if (!isSuperAdmin) {
        return user.sedeNombre ? (
            <Tooltip title="Tu sede">
                <Chip
                    icon={<StorefrontRoundedIcon />}
                    label={user.sedeNombre}
                    size="small"
                    variant="outlined"
                    sx={{ mr: 1, maxWidth: { xs: 120, sm: 220 } }}
                />
            </Tooltip>
        ) : null;
    }

    const handleChange = (value: string) => {
        setSelectedSedeId(value === ALL ? null : Number(value));
        // Recargar para que todas las pantallas traigan los datos de la nueva sede.
        window.location.reload();
    };

    return (
        <Tooltip title={selectedSedeId == null ? "Viendo todas las sedes: elige una para vender, abrir caja o crear productos" : "Sede activa"}>
            <TextField
                select
                size="small"
                value={selectedSedeId != null ? String(selectedSedeId) : ALL}
                onChange={(e) => handleChange(e.target.value)}
                sx={{ mr: 1, minWidth: { xs: 130, sm: 200 }, "& .MuiSelect-select": { py: 0.75 } }}
                slotProps={{
                    input: {
                        startAdornment: <StorefrontRoundedIcon fontSize="small" sx={{ mr: 1, color: "text.secondary" }} />,
                    },
                }}
            >
                <MenuItem value={ALL}>Todas las sedes</MenuItem>
                {sedes.filter((s) => s.isActive).map((s) => (
                    <MenuItem key={s.id} value={String(s.id)}>{s.nombre}</MenuItem>
                ))}
            </TextField>
        </Tooltip>
    );
}
