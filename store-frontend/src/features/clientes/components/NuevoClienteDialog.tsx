"use client";

import { useEffect, useState } from "react";
import {
    Alert,
    Button,
    CircularProgress,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    IconButton,
    InputAdornment,
    MenuItem,
    Stack,
    TextField,
    Typography,
} from "@mui/material";
import SearchRoundedIcon from "@mui/icons-material/SearchRounded";
import { ClientLookupService } from "@/features/cash/services/clientLookup.service";
import { ClientesService, apiError, type Cliente, type ClienteRequest } from "../services/clientes.service";
import ClienteDatosForm, { emailOk } from "./ClienteDatosForm";

const RULES: Record<string, { label: string; regex: RegExp; max: number; numeric: boolean }> = {
    "1": { label: "DNI", regex: /^\d{8}$/, max: 8, numeric: true },
    "4": { label: "Carnet de extranjería", regex: /^[A-Z0-9]{1,12}$/, max: 12, numeric: false },
    "7": { label: "Pasaporte", regex: /^[A-Z0-9]{1,12}$/, max: 12, numeric: false },
    "6": { label: "RUC", regex: /^\d{11}$/, max: 11, numeric: true },
};

interface Props {
    open: boolean;
    onClose: () => void;
    onCreated: (c: Cliente) => void;
}

/** Registrar un cliente a mano (en la sede actual). La lupa trae el nombre de PeruAPI (DNI/RUC). */
export default function NuevoClienteDialog({ open, onClose, onCreated }: Props) {
    const [docType, setDocType] = useState("1");
    const [numero, setNumero] = useState("");
    const [datos, setDatos] = useState<ClienteRequest>({ nombre: "" });
    const [saving, setSaving] = useState(false);
    const [searching, setSearching] = useState(false);
    const [msg, setMsg] = useState<{ text: string; severity: "info" | "warning" | "error" } | null>(null);

    useEffect(() => {
        if (!open) return;
        setDocType("1");
        setNumero("");
        setDatos({ nombre: "" });
        setMsg(null);
    }, [open]);

    const rule = RULES[docType];
    const valid = rule.regex.test(numero) && datos.nombre.trim() && emailOk(datos.email);

    const buscar = async () => {
        if (!rule.regex.test(numero)) {
            setMsg({ text: `Ingresa un ${rule.label} válido.`, severity: "error" });
            return;
        }
        setSearching(true);
        setMsg(null);
        try {
            const r = await ClientLookupService.buscar(docType, numero, false);
            if (r.ok && r.clienteId) {
                setMsg({ text: `Ya está registrado como "${r.nombre}". Ábrelo desde la lista para editar sus datos.`, severity: "warning" });
            } else if (r.ok && r.nombre) {
                setDatos((d) => ({ ...d, nombre: r.nombre ?? d.nombre, direccion: d.direccion || r.direccion || "" }));
                setMsg({ text: "Nombre encontrado en PeruAPI.", severity: "info" });
            } else {
                setMsg({ text: r.message ?? "No se encontró: escribe el nombre a mano.", severity: "info" });
            }
        } catch {
            setMsg({ text: "No se pudo consultar el documento.", severity: "error" });
        } finally {
            setSearching(false);
        }
    };

    const guardar = async () => {
        setSaving(true);
        setMsg(null);
        try {
            const c = await ClientesService.create({ ...datos, docType, numero });
            onCreated(c);
            onClose();
        } catch (err) {
            setMsg({ text: apiError(err, "No se pudo registrar el cliente."), severity: "error" });
        } finally {
            setSaving(false);
        }
    };

    return (
        <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
            <DialogTitle fontWeight={700}>Nuevo cliente</DialogTitle>
            <DialogContent dividers>
                <Stack spacing={2}>
                    <Typography variant="body2" color="text.secondary">
                        Los clientes también se registran solos al vender con documento.
                    </Typography>
                    {msg && <Alert severity={msg.severity}>{msg.text}</Alert>}
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                        <TextField select label="Documento" size="small" value={docType} sx={{ minWidth: { sm: 210 } }}
                            onChange={(e) => { setDocType(e.target.value); setNumero(""); setMsg(null); }}>
                            <MenuItem value="1">DNI</MenuItem>
                            <MenuItem value="4">Carnet de extranjería</MenuItem>
                            <MenuItem value="7">Pasaporte</MenuItem>
                            <MenuItem value="6">RUC</MenuItem>
                        </TextField>
                        <TextField
                            label={`Número de ${rule.label}`}
                            size="small"
                            fullWidth
                            required
                            value={numero}
                            onChange={(e) => setNumero((rule.numeric
                                ? e.target.value.replace(/\D/g, "")
                                : e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, "")).slice(0, rule.max))}
                            onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); void buscar(); } }}
                            slotProps={{
                                input: {
                                    endAdornment: (
                                        <InputAdornment position="end">
                                            <IconButton size="small" edge="end" onClick={() => void buscar()} disabled={searching}
                                                aria-label="Buscar documento">
                                                {searching ? <CircularProgress size={18} /> : <SearchRoundedIcon fontSize="small" />}
                                            </IconButton>
                                        </InputAdornment>
                                    ),
                                },
                            }}
                        />
                    </Stack>
                    <ClienteDatosForm value={datos} onChange={setDatos} disabled={saving}
                        nombreLabel={docType === "6" ? "Razón social" : "Nombre completo"} />
                </Stack>
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose} disabled={saving}>Cancelar</Button>
                <Button variant="contained" onClick={() => void guardar()} disabled={!valid || saving}
                    startIcon={saving ? <CircularProgress size={16} color="inherit" /> : undefined}>
                    Registrar cliente
                </Button>
            </DialogActions>
        </Dialog>
    );
}
