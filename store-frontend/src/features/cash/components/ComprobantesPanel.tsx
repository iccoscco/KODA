"use client";

import { useCallback, useEffect, useState } from "react";
import {
    Alert,
    Box,
    Button,
    Chip,
    CircularProgress,
    IconButton,
    MenuItem,
    Paper,
    Stack,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableHead,
    TableRow,
    TextField,
    ToggleButton,
    ToggleButtonGroup,
    Tooltip,
    Typography,
} from "@mui/material";
import SendRoundedIcon from "@mui/icons-material/SendRounded";
import SyncRoundedIcon from "@mui/icons-material/SyncRounded";
import RefreshRoundedIcon from "@mui/icons-material/RefreshRounded";
import ReplayRoundedIcon from "@mui/icons-material/ReplayRounded";
import CodeRoundedIcon from "@mui/icons-material/CodeRounded";
import FolderZipRoundedIcon from "@mui/icons-material/FolderZipRounded";
import { useHasPermission } from "@/shared/hooks/usePermission";
import { PERMISSIONS } from "@/shared/config/permissions";
import { formatDateTime } from "@/shared/utils/dateFormat";
import { ComprobanteService, type ComprobantePending, type DailySummaryResult } from "../services/comprobante.service";
import PendientesResumenView from "./sunat/PendientesResumenView";
import ResumenesView from "./sunat/ResumenesView";
import type { Comprobante, ComprobanteStatus, DocumentType } from "../types/salesTypes";
import { COMPROBANTE_COLOR, COMPROBANTE_LABEL, DOC_LABEL } from "../utils/comprobanteLabels";

const currency = (v: number) =>
    new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" }).format(v);

type Notice = { severity: "success" | "info" | "warning" | "error"; text: string };

type View = "comprobantes" | "pendientes" | "resumenes";

/**
 * Comprobantes electrónicos: envío de boletas a SUNAT (resumen diario), reintento de
 * facturas, consulta de estado y descarga de XML/CDR. Ambiente de pruebas (beta).
 */
export default function ComprobantesPanel() {
    const canManage = useHasPermission(PERMISSIONS.ORDERS.UPDATE);

    const [rows, setRows] = useState<Comprobante[]>([]);
    const [pending, setPending] = useState<ComprobantePending | null>(null);
    const [loading, setLoading] = useState(false);
    const [busy, setBusy] = useState<null | "refresh" | number>(null);
    const [notice, setNotice] = useState<Notice | null>(null);
    const [view, setView] = useState<View>("comprobantes");
    /** Resumen recién enviado: se abre su detalle en la vista de resúmenes. */
    const [openResumenId, setOpenResumenId] = useState<number | null>(null);

    const [tipo, setTipo] = useState<DocumentType | "">("");
    const [estado, setEstado] = useState<ComprobanteStatus | "">("");

    const load = useCallback(async () => {
        setLoading(true);
        try {
            const [list, counts] = await Promise.all([
                ComprobanteService.list({
                    tipo: tipo || undefined,
                    estado: estado || undefined,
                }),
                ComprobanteService.pending(),
            ]);
            setRows(list);
            setPending(counts);
        } catch {
            setNotice({ severity: "error", text: "No se pudieron cargar los comprobantes." });
        } finally {
            setLoading(false);
        }
    }, [tipo, estado]);

    useEffect(() => {
        void load();
    }, [load]);

    /** Resultado del envío de un resumen desde "Pendientes de envío". */
    const handleSummarySent = (res: DailySummaryResult) => {
        const severity: Notice["severity"] =
            res.estado === "ACEPTADO" ? "success"
                : res.estado === "RECHAZADO" ? "error"
                    : res.estado === "ENVIADO" || res.estado === "SIN_BOLETAS" ? "info"
                        : "warning";
        setNotice({ severity, text: res.mensaje });
        void load();
        if (res.envioId != null && (res.estado === "ACEPTADO" || res.estado === "ENVIADO" || res.estado === "RECHAZADO")) {
            setOpenResumenId(res.envioId);
            setView("resumenes");
        }
    };

    const handleRefresh = async () => {
        setBusy("refresh");
        setNotice(null);
        try {
            await ComprobanteService.refreshFromSunat();
            setNotice({ severity: "info", text: "Estado consultado en SUNAT. Si algo sigue \"esperando respuesta\", SUNAT aún lo está procesando." });
            await load();
        } catch {
            setNotice({ severity: "error", text: "No se pudo consultar a SUNAT. Intenta de nuevo en unos minutos." });
        } finally {
            setBusy(null);
        }
    };

    const handleResend = async (c: Comprobante) => {
        setBusy(c.id);
        setNotice(null);
        try {
            const res = await ComprobanteService.resendInvoice(c.id);
            setNotice({
                severity: res.estado === "ACEPTADO" ? "success" : "warning",
                text: `${res.numero}: ${COMPROBANTE_LABEL[res.estado]}${res.descripcionSunat ? ` — ${res.descripcionSunat}` : ""}`,
            });
            await load();
        } catch {
            setNotice({ severity: "error", text: "No se pudo reenviar la factura." });
        } finally {
            setBusy(null);
        }
    };

    const handleDownload = async (c: Comprobante, kind: "xml" | "cdr") => {
        try {
            await ComprobanteService.download(c.id, kind, `${c.numero}.${kind === "xml" ? "xml" : "zip"}`);
        } catch {
            setNotice({ severity: "error", text: `No se pudo descargar el ${kind.toUpperCase()}.` });
        }
    };

    const boletas = pending?.boletasPendientes ?? 0;
    const globalBusy = busy !== null;

    return (
        <Box>
            <Alert severity="info" sx={{ mb: 2 }}>
                Ambiente de <strong>pruebas (beta)</strong> de SUNAT: los comprobantes no tienen validez tributaria.
                Las facturas se envían solas al vender; las boletas se informan en el resumen diario (automático a las 23:00).
            </Alert>

            {notice && (
                <Alert severity={notice.severity} onClose={() => setNotice(null)} sx={{ mb: 2 }}>
                    {notice.text}
                </Alert>
            )}

            <Stack direction={{ xs: "column", md: "row" }} spacing={1.5} sx={{ mb: 2 }} alignItems={{ md: "center" }}>
                <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap sx={{ flex: 1 }}>
                    <Chip color={boletas > 0 ? "info" : "default"} label={`Boletas por enviar: ${boletas}`} />
                    <Chip color={(pending?.facturasPendientes ?? 0) > 0 ? "warning" : "default"} label={`Facturas pendientes: ${pending?.facturasPendientes ?? 0}`} />
                    <Chip color={(pending?.esperandoSunat ?? 0) > 0 ? "info" : "default"} variant="outlined" label={`Esperando SUNAT: ${pending?.esperandoSunat ?? 0}`} />
                    <Chip color={(pending?.rechazados ?? 0) > 0 ? "error" : "default"} variant="outlined" label={`Rechazados: ${pending?.rechazados ?? 0}`} />
                </Stack>

                {canManage && (
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
                        <Button
                            variant="contained"
                            startIcon={<SendRoundedIcon />}
                            disabled={globalBusy || boletas === 0}
                            onClick={() => setView("pendientes")}
                        >
                            Enviar boletas a SUNAT
                        </Button>
                        <Button
                            variant="outlined"
                            startIcon={busy === "refresh" ? <CircularProgress size={16} /> : <SyncRoundedIcon />}
                            disabled={globalBusy}
                            onClick={handleRefresh}
                        >
                            Consultar estado en SUNAT
                        </Button>
                    </Stack>
                )}
            </Stack>

            <ToggleButtonGroup
                exclusive
                size="small"
                color="primary"
                value={view}
                onChange={(_, v: View | null) => v && setView(v)}
                sx={{ mb: 2, flexWrap: "wrap" }}
            >
                <ToggleButton value="comprobantes">Comprobantes</ToggleButton>
                <ToggleButton value="pendientes">Pendientes de envío ({boletas})</ToggleButton>
                <ToggleButton value="resumenes">Resúmenes diarios</ToggleButton>
            </ToggleButtonGroup>

            {view === "pendientes" && <PendientesResumenView onSent={handleSummarySent} />}

            {view === "resumenes" && (
                <ResumenesView openId={openResumenId} onOpened={() => setOpenResumenId(null)} />
            )}

            {view === "comprobantes" && (<>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ mb: 2 }} alignItems={{ sm: "center" }}>
                <TextField select size="small" label="Tipo" value={tipo} onChange={(e) => setTipo(e.target.value as DocumentType | "")} sx={{ minWidth: 150 }}>
                    <MenuItem value="">Todos</MenuItem>
                    <MenuItem value="BOLETA">Boletas</MenuItem>
                    <MenuItem value="FACTURA">Facturas</MenuItem>
                    <MenuItem value="RECIBO">Recibos</MenuItem>
                </TextField>
                <TextField select size="small" label="Estado" value={estado} onChange={(e) => setEstado(e.target.value as ComprobanteStatus | "")} sx={{ minWidth: 240 }}>
                    <MenuItem value="">Todos</MenuItem>
                    {(Object.keys(COMPROBANTE_LABEL) as ComprobanteStatus[]).map((k) => (
                        <MenuItem key={k} value={k}>{COMPROBANTE_LABEL[k]}</MenuItem>
                    ))}
                </TextField>
                <Tooltip title="Actualizar lista">
                    <span>
                        <IconButton onClick={() => void load()} disabled={loading || globalBusy} aria-label="Actualizar">
                            <RefreshRoundedIcon />
                        </IconButton>
                    </span>
                </Tooltip>
                {loading && <CircularProgress size={20} />}
            </Stack>

            <TableContainer component={Paper} variant="outlined">
                <Table size="small">
                    <TableHead>
                        <TableRow>
                            <TableCell>Fecha</TableCell>
                            <TableCell>Comprobante</TableCell>
                            <TableCell>Cliente</TableCell>
                            <TableCell align="right">Total</TableCell>
                            <TableCell>Estado</TableCell>
                            <TableCell>Respuesta SUNAT</TableCell>
                            <TableCell align="right">Acciones</TableCell>
                        </TableRow>
                    </TableHead>
                    <TableBody>
                        {rows.length === 0 && !loading && (
                            <TableRow>
                                <TableCell colSpan={7} align="center" sx={{ py: 4 }}>
                                    <Typography variant="body2" color="text.secondary">No hay comprobantes con este filtro.</Typography>
                                </TableCell>
                            </TableRow>
                        )}
                        {rows.map((c) => {
                            const canResend = canManage && c.tipoDoc === "FACTURA"
                                && (c.estado === "PENDIENTE_SUNAT" || c.estado === "RECHAZADO");
                            return (
                                <TableRow key={c.id} hover>
                                    <TableCell sx={{ whiteSpace: "nowrap" }}>{c.createdAt ? formatDateTime(c.createdAt) : c.fechaEmision ?? "—"}</TableCell>
                                    <TableCell sx={{ whiteSpace: "nowrap" }}>
                                        <strong>{DOC_LABEL[c.tipoDoc]}</strong> {c.numero}
                                    </TableCell>
                                    <TableCell>{c.clienteNombre ?? "—"}</TableCell>
                                    <TableCell align="right">{currency(c.total)}</TableCell>
                                    <TableCell>
                                        <Chip size="small" color={COMPROBANTE_COLOR[c.estado]} label={COMPROBANTE_LABEL[c.estado]} />
                                    </TableCell>
                                    <TableCell sx={{ maxWidth: 280 }}>
                                        <Typography variant="caption" color="text.secondary" sx={{ display: "block", overflow: "hidden", textOverflow: "ellipsis" }} title={c.descripcionSunat ?? undefined}>
                                            {c.descripcionSunat ?? "—"}
                                        </Typography>
                                    </TableCell>
                                    <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                                        {canResend && (
                                            <Tooltip title="Reenviar a SUNAT">
                                                <span>
                                                    <IconButton size="small" color="primary" disabled={globalBusy} onClick={() => void handleResend(c)}>
                                                        {busy === c.id ? <CircularProgress size={18} /> : <ReplayRoundedIcon fontSize="small" />}
                                                    </IconButton>
                                                </span>
                                            </Tooltip>
                                        )}
                                        {c.tieneXml && (
                                            <Tooltip title="Descargar XML">
                                                <IconButton size="small" onClick={() => void handleDownload(c, "xml")}>
                                                    <CodeRoundedIcon fontSize="small" />
                                                </IconButton>
                                            </Tooltip>
                                        )}
                                        {c.tieneCdr && (
                                            <Tooltip title="Descargar CDR (constancia de SUNAT)">
                                                <IconButton size="small" onClick={() => void handleDownload(c, "cdr")}>
                                                    <FolderZipRoundedIcon fontSize="small" />
                                                </IconButton>
                                            </Tooltip>
                                        )}
                                    </TableCell>
                                </TableRow>
                            );
                        })}
                    </TableBody>
                </Table>
            </TableContainer>

            </>)}
        </Box>
    );
}
