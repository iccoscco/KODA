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
    Stack,
    TextField,
} from "@mui/material";
import { CashService } from "../services/cash.service";
import type { CashRegisterRow } from "../types/cashTypes";

interface Props {
    register: CashRegisterRow | null;
    onClose: () => void;
    onSaved: (row: CashRegisterRow) => void;
}

/** Editar el nombre y las series SUNAT de una caja (punto de emisión). */
export default function CashRegisterSeriesDialog({ register, onClose, onSaved }: Props) {
    const [name, setName] = useState("");
    const [boleta, setBoleta] = useState("");
    const [factura, setFactura] = useState("");
    const [recibo, setRecibo] = useState("");
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (!register) return;
        setName(register.name);
        setBoleta(register.serieBoleta ?? "");
        setFactura(register.serieFactura ?? "");
        setRecibo(register.serieRecibo ?? "");
        setError(null);
    }, [register]);

    const up = (v: string) => v.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 4);
    const okB = /^B[A-Z0-9]{3}$/.test(boleta);
    const okF = /^F[A-Z0-9]{3}$/.test(factura);
    const okR = /^[A-Z0-9]{4}$/.test(recibo);
    const changedSeries = register != null
        && (boleta !== (register.serieBoleta ?? "") || factura !== (register.serieFactura ?? "") || recibo !== (register.serieRecibo ?? ""));

    const handleSave = async () => {
        if (!register) return;
        setSaving(true);
        setError(null);
        try {
            const row = await CashService.updateRegister(register.id, {
                name: name.trim(), serieBoleta: boleta, serieFactura: factura, serieRecibo: recibo,
            });
            onSaved(row);
            onClose();
        } catch (err) {
            setError((axios.isAxiosError(err) && err.response?.data?.message) || "No se pudo guardar la caja.");
        } finally {
            setSaving(false);
        }
    };

    return (
        <Dialog open={register != null} onClose={onClose} maxWidth="xs" fullWidth>
            <DialogTitle fontWeight={700}>Caja y series SUNAT</DialogTitle>
            <DialogContent dividers>
                {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
                <Stack spacing={2}>
                    <TextField label="Nombre de la caja" value={name} onChange={(e) => setName(e.target.value)} size="small" required fullWidth />
                    <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr 1fr", gap: 1.5 }}>
                        <TextField label="Boletas" value={boleta} onChange={(e) => setBoleta(up(e.target.value))} size="small"
                            error={!okB} helperText="B + 3" />
                        <TextField label="Facturas" value={factura} onChange={(e) => setFactura(up(e.target.value))} size="small"
                            error={!okF} helperText="F + 3" />
                        <TextField label="Recibos" value={recibo} onChange={(e) => setRecibo(up(e.target.value))} size="small"
                            error={!okR} helperText="4 car." />
                    </Box>
                    <Alert severity={changedSeries ? "warning" : "info"}>
                        {changedSeries
                            ? "Los próximos comprobantes de esta caja usarán las nuevas series (cada serie lleva su propia numeración). Las series no pueden repetirse entre cajas."
                            : "Cada caja es un punto de emisión: sus boletas, facturas y recibos salen con estas series."}
                    </Alert>
                </Stack>
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose} disabled={saving}>Cancelar</Button>
                <Button variant="contained" onClick={() => void handleSave()} disabled={saving || !name.trim() || !okB || !okF || !okR}
                    startIcon={saving ? <CircularProgress size={16} color="inherit" /> : undefined}>
                    Guardar
                </Button>
            </DialogActions>
        </Dialog>
    );
}
