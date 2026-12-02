"use client";

import { useEffect, useState } from "react";
import { CircularProgress, MenuItem, TextField } from "@mui/material";
import { useAuthStore } from "@/store/auth.store";
import { useSedeStore } from "@/store/sede.store";
import { SedeService } from "../services/sedes.service";
import type { Sede } from "../types/sedesTypes";

interface Props {
    open: boolean;
    value: number | "";
    onChange: (id: number | "") => void;
    /** Al crear: preseleccionar la sede elegida en el selector superior. */
    preselect?: boolean;
}

/**
 * Sede de un usuario.
 * - SUPERADMIN: elige cualquier sede activa (obligatorio).
 * - Administrador de sede: siempre la suya (campo bloqueado).
 */
export default function SedeField({ open, value, onChange, preselect }: Props) {
    const me = useAuthStore((s) => s.user);
    const selected = useSedeStore((s) => s.selectedSedeId);
    const [sedes, setSedes] = useState<Sede[]>([]);
    const [loading, setLoading] = useState(false);
    const isSuperAdmin = !!me?.superAdmin;

    useEffect(() => {
        if (!open || !isSuperAdmin) return;
        setLoading(true);
        SedeService.list()
            .then((list) => {
                const activas = list.filter((s) => s.isActive);
                setSedes(activas);
                if (preselect && value === "" && selected != null && activas.some((s) => s.id === selected)) {
                    onChange(selected);
                }
            })
            .catch(() => setSedes([]))
            .finally(() => setLoading(false));
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [open, isSuperAdmin]);

    if (!isSuperAdmin) {
        return (
            <TextField
                label="Sede"
                value={me?.sedeNombre ?? "—"}
                fullWidth size="small" disabled
                helperText="Los usuarios que crees quedan en tu sede."
            />
        );
    }

    return (
        <TextField
            select
            label="Sede"
            value={value}
            onChange={(e) => onChange(e.target.value === "" ? "" : Number(e.target.value))}
            fullWidth required size="small"
            disabled={loading}
            helperText="El usuario solo verá los datos de esta sede."
            slotProps={loading ? { input: { endAdornment: <CircularProgress size={16} sx={{ mr: 2 }} /> } } : undefined}
        >
            {sedes.map((s) => (
                <MenuItem key={s.id} value={s.id}>{s.nombre}</MenuItem>
            ))}
        </TextField>
    );
}
