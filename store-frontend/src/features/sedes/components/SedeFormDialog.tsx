"use client";

import { useEffect, useState } from "react";
import axios from "axios";
import {
    Alert,
    Box,
    Button,
    CircularProgress,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    Divider,
    Stack,
    TextField,
    Typography,
} from "@mui/material";
import { SedeService } from "../services/sedes.service";
import type { Sede, SedeRequest } from "../types/sedesTypes";

interface Props {
    open: boolean;
    /** null = crear. */
    sede: Sede | null;
    /** Sugerencia del código de establecimiento para una sede nueva. */
    suggestedNumber?: number;
    onClose: () => void;
    onSaved: () => void;
}

const empty = (n?: number): SedeRequest => {
    return {
        nombre: "",
        direccion: "",
        telefono: "",
        codigoEstablecimiento: String((n ?? 2) - 1).padStart(4, "0"),
    };
};

export default function SedeFormDialog({ open, sede, suggestedNumber, onClose, onSaved }: Props) {
    const [form, setForm] = useState<SedeRequest>(empty(suggestedNumber));
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (!open) return;
        setError(null);
        setForm(sede
            ? {
                nombre: sede.nombre,
                direccion: sede.direccion ?? "",
                telefono: sede.telefono ?? "",
                codigoEstablecimiento: sede.codigoEstablecimiento,
            }
            : empty(suggestedNumber));
    }, [open, sede, suggestedNumber]);

    const set = (k: keyof SedeRequest) => (e: React.ChangeEvent<HTMLInputElement>) =>
        setForm((f) => ({ ...f, [k]: e.target.value }));

    const valid = form.nombre.trim()
        && (form.direccion ?? "").trim()
        && /^\d{4}$/.test(form.codigoEstablecimiento);

    const handleSave = async () => {
        setSaving(true);
        setError(null);
        try {
            if (sede) await SedeService.update(sede.id, form);
            else await SedeService.create(form);
            onSaved();
            onClose();
        } catch (err) {
            const msg = axios.isAxiosError(err) ? err.response?.data?.message : null;
            setError(msg ?? "No se pudo guardar la sede.");
        } finally {
            setSaving(false);
        }
    };

    return (
        <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
            <DialogTitle fontWeight={700}>{sede ? "Editar sede" : "Nueva sede"}</DialogTitle>
            <DialogContent dividers>
                {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
                <Stack spacing={2}>
                    <TextField label="Nombre" value={form.nombre} onChange={set("nombre")} required size="small" fullWidth />
                    <TextField label="Dirección" value={form.direccion} onChange={set("direccion")} size="small" fullWidth required
                        helperText="Dirección del local: sale en los comprobantes de esta sede (la razón social y el RUC son los de la empresa)." />
                    <TextField label="Teléfono" value={form.telefono} onChange={set("telefono")} size="small" fullWidth />

                    <Divider />
                    <Typography variant="subtitle2" fontWeight={700}>Facturación electrónica (SUNAT)</Typography>
                    <TextField
                        label="Código de establecimiento"
                        value={form.codigoEstablecimiento}
                        onChange={(e) => setForm((f) => ({ ...f, codigoEstablecimiento: e.target.value.replace(/\D/g, "").slice(0, 4) }))}
                        size="small"
                        required
                        error={!!form.codigoEstablecimiento && !/^\d{4}$/.test(form.codigoEstablecimiento)}
                        helperText="Código del local anexo registrado en SUNAT (0000 = domicilio fiscal)."
                    />
                    <Alert severity="info">
                        Las series de boletas, facturas y recibos son de cada <strong>caja</strong> (punto de emisión).
                        {sede ? " Se editan en Caja." : " Al crear la sede se crea su \"Caja principal\" con las siguientes series libres."}
                    </Alert>
                </Stack>
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose} disabled={saving}>Cancelar</Button>
                <Button variant="contained" onClick={() => void handleSave()} disabled={!valid || saving}
                    startIcon={saving ? <CircularProgress size={16} color="inherit" /> : undefined}>
                    {sede ? "Guardar" : "Crear sede"}
                </Button>
            </DialogActions>
        </Dialog>
    );
}
