"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
    Alert,
    Box,
    Button,
    Chip,
    CircularProgress,
    IconButton,
    Paper,
    Switch,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableHead,
    TableRow,
    Tooltip,
    Typography,
} from "@mui/material";
import AddRoundedIcon from "@mui/icons-material/AddRounded";
import EditRoundedIcon from "@mui/icons-material/EditRounded";
import StorefrontRoundedIcon from "@mui/icons-material/StorefrontRounded";
import axios from "axios";
import { useAuthStore } from "@/store/auth.store";
import { SedeService } from "./services/sedes.service";
import type { Sede } from "./types/sedesTypes";
import SedeFormDialog from "./components/SedeFormDialog";

/** Administración de sedes: solo SUPERADMIN. */
export default function Sedes() {
    const router = useRouter();
    const user = useAuthStore((s) => s.user);
    const hydrated = useAuthStore((s) => s._hasHydrated);
    const [sedes, setSedes] = useState<Sede[]>([]);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [editing, setEditing] = useState<Sede | null>(null);
    const [formOpen, setFormOpen] = useState(false);

    const load = useCallback(async () => {
        setLoading(true);
        try {
            setSedes(await SedeService.list());
        } catch {
            setError("No se pudieron cargar las sedes.");
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        if (!hydrated) return;
        if (!user?.superAdmin) {
            router.replace("/dashboard");
            return;
        }
        void load();
    }, [hydrated, user, router, load]);

    const toggle = async (s: Sede) => {
        setError(null);
        try {
            await SedeService.setActive(s.id, !s.isActive);
            await load();
        } catch (err) {
            setError((axios.isAxiosError(err) && err.response?.data?.message) || "No se pudo cambiar el estado.");
        }
    };

    if (!hydrated || !user?.superAdmin) return null;

    return (
        <Box>
            <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", mb: 2, gap: 2, flexWrap: "wrap" }}>
                <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
                    <StorefrontRoundedIcon color="primary" />
                    <Typography variant="h5" fontWeight={800}>Sedes</Typography>
                    {loading && <CircularProgress size={20} />}
                </Box>
                <Button variant="contained" startIcon={<AddRoundedIcon />} onClick={() => { setEditing(null); setFormOpen(true); }}>
                    Nueva sede
                </Button>
            </Box>

            <Alert severity="info" sx={{ mb: 2 }}>
                Cada sede tiene sus propios productos, categorías, cajas, ventas y comprobantes; las series SUNAT son de cada caja. Sus usuarios solo ven lo de su sede;
                el superadmin elige la sede en el selector de la parte superior. Al crear una sede se crea también su &quot;Caja principal&quot;.
            </Alert>
            {error && <Alert severity="error" sx={{ mb: 2 }} onClose={() => setError(null)}>{error}</Alert>}

            <TableContainer component={Paper} variant="outlined">
                <Table size="small">
                    <TableHead>
                        <TableRow>
                            <TableCell>Nombre</TableCell>
                            <TableCell>Dirección</TableCell>
                            <TableCell>Cód. SUNAT</TableCell>
                            <TableCell align="center">Cajas</TableCell>
                            <TableCell align="center">Usuarios</TableCell>
                            <TableCell align="center">Activa</TableCell>
                            <TableCell align="center">Editar</TableCell>
                        </TableRow>
                    </TableHead>
                    <TableBody>
                        {sedes.map((s) => (
                            <TableRow key={s.id} hover>
                                <TableCell><strong>{s.nombre}</strong></TableCell>
                                <TableCell>
                                    {s.direccion ?? (
                                        <Chip size="small" color="warning" label="Falta dirección" onClick={() => { setEditing(s); setFormOpen(true); }} />
                                    )}
                                </TableCell>
                                <TableCell><code>{s.codigoEstablecimiento}</code></TableCell>
                                <TableCell align="center">{s.cajas}</TableCell>
                                <TableCell align="center">{s.usuarios}</TableCell>
                                <TableCell align="center">
                                    <Switch checked={s.isActive} onChange={() => void toggle(s)} size="small" />
                                </TableCell>
                                <TableCell align="center">
                                    <Tooltip title="Editar">
                                        <IconButton size="small" onClick={() => { setEditing(s); setFormOpen(true); }}>
                                            <EditRoundedIcon fontSize="small" />
                                        </IconButton>
                                    </Tooltip>
                                </TableCell>
                            </TableRow>
                        ))}
                    </TableBody>
                </Table>
            </TableContainer>

            <SedeFormDialog
                open={formOpen}
                sede={editing}
                suggestedNumber={sedes.length + 1}
                onClose={() => setFormOpen(false)}
                onSaved={() => void load()}
            />
        </Box>
    );
}
