"use client";

import { useCallback, useEffect, useState } from "react";
import {
    Alert,
    Box,
    Button,
    Chip,
    CircularProgress,
    InputAdornment,
    Paper,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableHead,
    TableRow,
    TextField,
    Typography,
} from "@mui/material";
import ContactsRoundedIcon from "@mui/icons-material/ContactsRounded";
import SearchRoundedIcon from "@mui/icons-material/SearchRounded";
import PersonAddAlt1RoundedIcon from "@mui/icons-material/PersonAddAlt1Rounded";
import { formatDateTime } from "@/shared/utils/dateFormat";
import { useHasPermission } from "@/shared/hooks/usePermission";
import { PERMISSIONS } from "@/shared/config/permissions";
import { useAuthStore } from "@/store/auth.store";
import { useSedeStore } from "@/store/sede.store";
import { ClientesService, DOC_TYPE_LABEL, type Cliente } from "./services/clientes.service";
import ClienteHistorialDialog from "./components/ClienteHistorialDialog";
import NuevoClienteDialog from "./components/NuevoClienteDialog";

const currency = (v: number) =>
    new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" }).format(v);

/** Clientes registrados de la sede: datos de contacto e historial de compras. */
export default function Clientes() {
    const canCreate = useHasPermission(PERMISSIONS.ORDERS.CREATE);
    const isSuperAdmin = useAuthStore((s) => !!s.user?.superAdmin);
    const sedeElegida = useSedeStore((s) => s.selectedSedeId);
    const verSede = isSuperAdmin && sedeElegida == null;

    const [search, setSearch] = useState("");
    const [debounced, setDebounced] = useState("");
    const [rows, setRows] = useState<Cliente[]>([]);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [selected, setSelected] = useState<number | null>(null);
    const [nuevoOpen, setNuevoOpen] = useState(false);

    useEffect(() => {
        const t = setTimeout(() => setDebounced(search.trim()), 350);
        return () => clearTimeout(t);
    }, [search]);

    const load = useCallback(async () => {
        setLoading(true);
        setError(null);
        try {
            setRows(await ClientesService.list(debounced || undefined));
        } catch {
            setError("No se pudieron cargar los clientes.");
        } finally {
            setLoading(false);
        }
    }, [debounced]);

    useEffect(() => {
        void load();
    }, [load]);

    return (
        <Box>
            <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 2, mb: 2, flexWrap: "wrap" }}>
                <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
                    <ContactsRoundedIcon color="primary" />
                    <Typography variant="h5" fontWeight={800}>Clientes</Typography>
                    {loading && <CircularProgress size={20} />}
                </Box>
                {canCreate && (
                    <Button
                        variant="contained"
                        startIcon={<PersonAddAlt1RoundedIcon />}
                        onClick={() => setNuevoOpen(true)}
                        disabled={verSede}
                        title={verSede ? "Elige una sede en la parte superior para registrar clientes" : undefined}
                    >
                        Nuevo cliente
                    </Button>
                )}
            </Box>

            <Alert severity="info" sx={{ mb: 2 }}>
                Los clientes se registran solos al vender con DNI, carnet de extranjería, pasaporte o RUC, y el buscador de la
                venta los encuentra al instante. Ábrelos para añadir teléfonos, correo, dirección y notas.
            </Alert>

            <TextField
                placeholder="Buscar por nombre, documento, teléfono o correo…"
                size="small"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                sx={{ mb: 2, width: { xs: "100%", sm: 440 } }}
                slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchRoundedIcon /></InputAdornment> } }}
            />
            {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

            <TableContainer component={Paper} variant="outlined">
                <Table size="small">
                    <TableHead>
                        <TableRow>
                            <TableCell>Cliente</TableCell>
                            <TableCell>Documento</TableCell>
                            <TableCell>Contacto</TableCell>
                            {verSede && <TableCell>Sede</TableCell>}
                            <TableCell align="center">Compras</TableCell>
                            <TableCell align="right">Total comprado</TableCell>
                            <TableCell>Última compra</TableCell>
                        </TableRow>
                    </TableHead>
                    <TableBody>
                        {rows.length === 0 && !loading && (
                            <TableRow>
                                <TableCell colSpan={verSede ? 7 : 6} align="center" sx={{ py: 4 }}>
                                    <Typography variant="body2" color="text.secondary">
                                        {debounced ? "No hay clientes que coincidan." : "Aún no hay clientes registrados."}
                                    </Typography>
                                </TableCell>
                            </TableRow>
                        )}
                        {rows.map((r) => (
                            <TableRow key={r.id} hover sx={{ cursor: "pointer" }} onClick={() => setSelected(r.id)}>
                                <TableCell><strong>{r.nombre}</strong></TableCell>
                                <TableCell sx={{ whiteSpace: "nowrap" }}>
                                    <Chip size="small" variant="outlined" label={DOC_TYPE_LABEL[r.docType] ?? r.docType} sx={{ mr: 1 }} />
                                    {r.numero}
                                </TableCell>
                                <TableCell>
                                    <Typography variant="body2">{r.telefono ?? ""}</Typography>
                                    <Typography variant="caption" color="text.secondary">{r.email ?? ""}</Typography>
                                    {!r.telefono && !r.email && <Typography variant="caption" color="text.disabled">—</Typography>}
                                </TableCell>
                                {verSede && <TableCell>{r.sedeNombre}</TableCell>}
                                <TableCell align="center">
                                    {r.compras}
                                    {r.anulados > 0 && (
                                        <Typography component="span" variant="caption" color="text.secondary"> (+{r.anulados} anul.)</Typography>
                                    )}
                                </TableCell>
                                <TableCell align="right">{currency(r.total)}</TableCell>
                                <TableCell sx={{ whiteSpace: "nowrap" }}>{r.ultimaCompra ? formatDateTime(r.ultimaCompra) : "—"}</TableCell>
                            </TableRow>
                        ))}
                    </TableBody>
                </Table>
            </TableContainer>

            <ClienteHistorialDialog clienteId={selected} onClose={() => setSelected(null)} onChanged={() => void load()} />
            <NuevoClienteDialog
                open={nuevoOpen}
                onClose={() => setNuevoOpen(false)}
                onCreated={(c) => { void load(); setSelected(c.id); }}
            />
        </Box>
    );
}
