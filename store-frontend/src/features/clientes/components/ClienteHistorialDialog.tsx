"use client";

import { Fragment, useCallback, useEffect, useState } from "react";
import {
    Alert,
    Box,
    Button,
    Chip,
    CircularProgress,
    Collapse,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    IconButton,
    Paper,
    Tab,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableHead,
    TableRow,
    Tabs,
    Tooltip,
    Typography,
} from "@mui/material";
import CloseRoundedIcon from "@mui/icons-material/CloseRounded";
import KeyboardArrowDownRoundedIcon from "@mui/icons-material/KeyboardArrowDownRounded";
import KeyboardArrowUpRoundedIcon from "@mui/icons-material/KeyboardArrowUpRounded";
import ReceiptLongRoundedIcon from "@mui/icons-material/ReceiptLongRounded";
import SaveRoundedIcon from "@mui/icons-material/SaveRounded";
import { formatDateTime } from "@/shared/utils/dateFormat";
import { useHasPermission } from "@/shared/hooks/usePermission";
import { PERMISSIONS } from "@/shared/config/permissions";
import { CashService } from "@/features/cash/services/cash.service";
import { COMPROBANTE_COLOR, COMPROBANTE_LABEL, DOC_LABEL } from "@/features/cash/utils/comprobanteLabels";
import {
    ClientesService,
    DOC_TYPE_LABEL,
    apiError,
    type ClienteHistorial,
    type ClienteRequest,
} from "../services/clientes.service";
import ClienteDatosForm, { emailOk } from "./ClienteDatosForm";

const currency = (v: number | null | undefined) =>
    new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" }).format(v ?? 0);

interface Props {
    clienteId: number | null;
    onClose: () => void;
    /** Se editaron los datos: refrescar la lista. */
    onChanged?: () => void;
}

function Stat({ label, value }: { label: string; value: string }) {
    return (
        <Paper variant="outlined" sx={{ p: 1.5, flex: 1, minWidth: 130 }}>
            <Typography variant="caption" color="text.secondary" display="block">{label}</Typography>
            <Typography variant="h6" fontWeight={800}>{value}</Typography>
        </Paper>
    );
}

/** Ficha del cliente: datos de contacto (editables), comprobantes con su detalle y productos más comprados. */
export default function ClienteHistorialDialog({ clienteId, onClose, onChanged }: Props) {
    const canEdit = useHasPermission(PERMISSIONS.ORDERS.CREATE);
    const [data, setData] = useState<ClienteHistorial | null>(null);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [tab, setTab] = useState(0);
    const [open, setOpen] = useState<number | null>(null);
    const [form, setForm] = useState<ClienteRequest>({ nombre: "" });
    const [saving, setSaving] = useState(false);
    const [saveMsg, setSaveMsg] = useState<{ text: string; ok: boolean } | null>(null);

    const load = useCallback(async (id: number) => {
        setLoading(true);
        setError(null);
        try {
            const h = await ClientesService.historial(id);
            setData(h);
            const c = h.cliente;
            setForm({
                nombre: c.nombre,
                email: c.email ?? "",
                telefono: c.telefono ?? "",
                telefono2: c.telefono2 ?? "",
                direccion: c.direccion ?? "",
                notas: c.notas ?? "",
            });
        } catch {
            setError("No se pudo cargar el cliente.");
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        setData(null);
        setTab(0);
        setOpen(null);
        setSaveMsg(null);
        if (clienteId != null) void load(clienteId);
    }, [clienteId, load]);

    const guardar = async () => {
        if (clienteId == null) return;
        setSaving(true);
        setSaveMsg(null);
        try {
            await ClientesService.update(clienteId, form);
            setSaveMsg({ text: "Datos guardados.", ok: true });
            await load(clienteId);
            onChanged?.();
        } catch (err) {
            setSaveMsg({ text: apiError(err, "No se pudieron guardar los datos."), ok: false });
        } finally {
            setSaving(false);
        }
    };

    const verComprobante = (orderId: number) => {
        const w = window.open("", "_blank");
        if (w) void CashService.openReceipt(orderId, w);
    };

    const c = data?.cliente;

    return (
        <Dialog open={clienteId != null} onClose={onClose} maxWidth="md" fullWidth scroll="paper">
            <DialogTitle sx={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 1 }}>
                <Box>
                    <Typography component="span" variant="h6" fontWeight={800} display="block">
                        {c?.nombre ?? "Cliente"}
                    </Typography>
                    {c && (
                        <Typography variant="body2" color="text.secondary">
                            {DOC_TYPE_LABEL[c.docType] ?? "Doc."} {c.numero} · {c.sedeNombre}
                        </Typography>
                    )}
                </Box>
                <IconButton onClick={onClose} aria-label="Cerrar"><CloseRoundedIcon /></IconButton>
            </DialogTitle>
            <DialogContent dividers>
                {loading && !data && <Box sx={{ display: "flex", justifyContent: "center", py: 4 }}><CircularProgress /></Box>}
                {error && <Alert severity="error">{error}</Alert>}
                {data && c && (
                    <>
                        <Box sx={{ display: "flex", gap: 1.5, flexWrap: "wrap", mb: 2 }}>
                            <Stat label="Compras" value={String(c.compras)} />
                            <Stat label="Total comprado" value={currency(c.total)} />
                            <Stat label="Ticket promedio" value={currency(data.ticketPromedio)} />
                            <Stat label="Última compra" value={c.ultimaCompra ? formatDateTime(c.ultimaCompra) : "—"} />
                        </Box>

                        <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 1.5 }}>
                            <Tab label="Datos" />
                            <Tab label={`Comprobantes (${data.compras.length})`} />
                            <Tab label={`Productos comprados (${data.productos.length})`} />
                        </Tabs>

                        {tab === 0 && (
                            <Box>
                                {saveMsg && <Alert severity={saveMsg.ok ? "success" : "error"} sx={{ mb: 2 }}>{saveMsg.text}</Alert>}
                                <ClienteDatosForm value={form} onChange={setForm} disabled={!canEdit || saving}
                                    nombreLabel={c.docType === "6" ? "Razón social" : "Nombre completo"} />
                                {canEdit && (
                                    <Box sx={{ display: "flex", justifyContent: "flex-end", mt: 2 }}>
                                        <Button
                                            variant="contained"
                                            startIcon={saving ? <CircularProgress size={16} color="inherit" /> : <SaveRoundedIcon />}
                                            disabled={saving || !form.nombre.trim() || !emailOk(form.email)}
                                            onClick={() => void guardar()}
                                        >
                                            Guardar datos
                                        </Button>
                                    </Box>
                                )}
                                <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 1.5 }}>
                                    El documento no se puede cambiar. Registrado el {formatDateTime(c.createdAt)}.
                                </Typography>
                            </Box>
                        )}

                        {tab === 1 && (
                            <TableContainer component={Paper} variant="outlined">
                                <Table size="small">
                                    <TableHead>
                                        <TableRow>
                                            <TableCell width={40} />
                                            <TableCell>Fecha</TableCell>
                                            <TableCell>Comprobante</TableCell>
                                            <TableCell align="right">Total</TableCell>
                                            <TableCell>Estado</TableCell>
                                            <TableCell align="center">Ver</TableCell>
                                        </TableRow>
                                    </TableHead>
                                    <TableBody>
                                        {data.compras.length === 0 && (
                                            <TableRow><TableCell colSpan={6} align="center">
                                                <Typography variant="body2" color="text.secondary">Aún no tiene compras.</Typography>
                                            </TableCell></TableRow>
                                        )}
                                        {data.compras.map((x) => {
                                            const expanded = open === x.comprobanteId;
                                            const anulado = x.estado === "ANULADO" || x.estado === "ANULACION_PENDIENTE";
                                            return (
                                                <Fragment key={x.comprobanteId}>
                                                    <TableRow hover sx={anulado ? { opacity: 0.6 } : undefined}>
                                                        <TableCell>
                                                            <IconButton size="small" onClick={() => setOpen(expanded ? null : x.comprobanteId)}
                                                                aria-label="Ver productos">
                                                                {expanded ? <KeyboardArrowUpRoundedIcon /> : <KeyboardArrowDownRoundedIcon />}
                                                            </IconButton>
                                                        </TableCell>
                                                        <TableCell sx={{ whiteSpace: "nowrap" }}>{formatDateTime(x.fecha)}</TableCell>
                                                        <TableCell sx={{ whiteSpace: "nowrap" }}>
                                                            <strong>{DOC_LABEL[x.tipoDoc]}</strong> {x.numero}
                                                        </TableCell>
                                                        <TableCell align="right">{currency(x.total)}</TableCell>
                                                        <TableCell>
                                                            <Chip size="small" color={COMPROBANTE_COLOR[x.estado]} label={COMPROBANTE_LABEL[x.estado]} />
                                                        </TableCell>
                                                        <TableCell align="center">
                                                            <Tooltip title="Ver / imprimir comprobante">
                                                                <IconButton size="small" color="primary" onClick={() => verComprobante(x.orderId)}>
                                                                    <ReceiptLongRoundedIcon fontSize="small" />
                                                                </IconButton>
                                                            </Tooltip>
                                                        </TableCell>
                                                    </TableRow>
                                                    <TableRow>
                                                        <TableCell colSpan={6} sx={{ py: 0, borderBottom: expanded ? undefined : "none" }}>
                                                            <Collapse in={expanded} unmountOnExit>
                                                                <Box sx={{ py: 1.5, pl: 5 }}>
                                                                    {x.vendedor && (
                                                                        <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.5 }}>
                                                                            Atendido por {x.vendedor}
                                                                        </Typography>
                                                                    )}
                                                                    <Table size="small">
                                                                        <TableHead>
                                                                            <TableRow>
                                                                                <TableCell>Producto</TableCell>
                                                                                <TableCell align="right">Cant.</TableCell>
                                                                                <TableCell align="right">P. unit.</TableCell>
                                                                                <TableCell align="right">Subtotal</TableCell>
                                                                            </TableRow>
                                                                        </TableHead>
                                                                        <TableBody>
                                                                            {x.items.map((it, i) => (
                                                                                <TableRow key={i}>
                                                                                    <TableCell>{it.producto}</TableCell>
                                                                                    <TableCell align="right">{it.cantidad}</TableCell>
                                                                                    <TableCell align="right">{currency(it.precioUnitario)}</TableCell>
                                                                                    <TableCell align="right">{currency(it.total)}</TableCell>
                                                                                </TableRow>
                                                                            ))}
                                                                        </TableBody>
                                                                    </Table>
                                                                </Box>
                                                            </Collapse>
                                                        </TableCell>
                                                    </TableRow>
                                                </Fragment>
                                            );
                                        })}
                                    </TableBody>
                                </Table>
                            </TableContainer>
                        )}

                        {tab === 2 && (
                            <TableContainer component={Paper} variant="outlined">
                                <Table size="small">
                                    <TableHead>
                                        <TableRow>
                                            <TableCell>Producto</TableCell>
                                            <TableCell align="right">Unidades</TableCell>
                                            <TableCell align="right">Veces</TableCell>
                                            <TableCell align="right">Total</TableCell>
                                            <TableCell>Última vez</TableCell>
                                        </TableRow>
                                    </TableHead>
                                    <TableBody>
                                        {data.productos.length === 0 && (
                                            <TableRow><TableCell colSpan={5} align="center">
                                                <Typography variant="body2" color="text.secondary">Sin compras vigentes.</Typography>
                                            </TableCell></TableRow>
                                        )}
                                        {data.productos.map((p) => (
                                            <TableRow key={`${p.productId}-${p.producto}`} hover>
                                                <TableCell>{p.producto}</TableCell>
                                                <TableCell align="right">{p.cantidad}</TableCell>
                                                <TableCell align="right">{p.veces}</TableCell>
                                                <TableCell align="right">{currency(p.total)}</TableCell>
                                                <TableCell sx={{ whiteSpace: "nowrap" }}>{formatDateTime(p.ultimaCompra)}</TableCell>
                                            </TableRow>
                                        ))}
                                    </TableBody>
                                </Table>
                            </TableContainer>
                        )}
                    </>
                )}
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose}>Cerrar</Button>
            </DialogActions>
        </Dialog>
    );
}
