"use client";

import { Box, TextField } from "@mui/material";
import type { ClienteRequest } from "../services/clientes.service";

interface Props {
    value: ClienteRequest;
    onChange: (v: ClienteRequest) => void;
    disabled?: boolean;
    /** Etiqueta del nombre (RUC = razón social). */
    nombreLabel?: string;
}

const phone = (v: string) => v.replace(/[^0-9+()\-\s]/g, "").slice(0, 30);

/** Nombre y datos de contacto del cliente (común a crear y editar). */
export default function ClienteDatosForm({ value, onChange, disabled, nombreLabel = "Nombre completo" }: Props) {
    const set = (k: keyof ClienteRequest, v: string) => onChange({ ...value, [k]: v });
    return (
        <Box sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" }, gap: 2 }}>
            <TextField label={nombreLabel} value={value.nombre} onChange={(e) => set("nombre", e.target.value)}
                size="small" required disabled={disabled} sx={{ gridColumn: { sm: "1 / -1" } }} />
            <TextField label="Teléfono / celular" value={value.telefono ?? ""} onChange={(e) => set("telefono", phone(e.target.value))}
                size="small" disabled={disabled} placeholder="Ej. 987 654 321" />
            <TextField label="Otro número" value={value.telefono2 ?? ""} onChange={(e) => set("telefono2", phone(e.target.value))}
                size="small" disabled={disabled} placeholder="WhatsApp, trabajo…" />
            <TextField label="Correo" type="email" value={value.email ?? ""} onChange={(e) => set("email", e.target.value)}
                size="small" disabled={disabled} sx={{ gridColumn: { sm: "1 / -1" } }} />
            <TextField label="Dirección" value={value.direccion ?? ""} onChange={(e) => set("direccion", e.target.value)}
                size="small" disabled={disabled} sx={{ gridColumn: { sm: "1 / -1" } }} />
            <TextField label="Notas" value={value.notas ?? ""} onChange={(e) => set("notas", e.target.value)}
                size="small" disabled={disabled} multiline minRows={2} sx={{ gridColumn: { sm: "1 / -1" } }}
                placeholder="Preferencias, tallas, recordatorios…" />
        </Box>
    );
}

export const emailOk = (e?: string | null) => !e || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(e.trim());
