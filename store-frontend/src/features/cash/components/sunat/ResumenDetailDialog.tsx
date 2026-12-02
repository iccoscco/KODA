"use client";

import { useCallback, useEffect, useState } from "react";
import {
    Alert,
    Box,
    Button,
    Chip,
    CircularProgress,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    Grid,
    IconButton,
    Paper,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableFooter,
    TableHead,
    TableRow,
    Typography,
} from "@mui/material";
import CloseRoundedIcon from "@mui/icons-material/CloseRounded";
import CodeRoundedIcon from "@mui/icons-material/CodeRounded";
import FolderZipRoundedIcon from "@mui/icons-material/FolderZipRounded";
import SyncRoundedIcon from "@mui/icons-material/SyncRounded";
import { useHasPermission } from "@/shared/hooks/usePermission";
import { PERMISSIONS } from "@/shared/config/permissions";
import { formatDateTime } from "@/shared/utils/dateFormat";
import { ComprobanteService, type SunatEnvio } from "../../services/comprobante.service";
import { COMPROBANTE_COLOR, COMPROBANTE_LABEL } from "../../utils/comprobanteLabels";
import { currency, DOC_TIPO_CLIENTE, ENVIO_ESTADO_COLOR, ENVIO_TIPO_LABEL, fmtDay } from "./sunatFormat";

interface Props {
    envioId: number | null;
    onClose: () => void;
    /** Avisar al padre para refrescar listas tras consultar el CDR. */
    onChanged?: () => void;
}

type Notice = { severity: "success" | "info" | "warning" | "error"; text: string };

function Field({ label, children }: { label: string; children: React.ReactNode }) {
    return (
        <Box>
            <Typography variant="caption" color="text.secondary" display="block">{label}</Typography>
            <Typography variant="body2" fontWeight={600} component="div" sx={{ wordBreak: "break-all" }}>{children}</Typography>
        </Box>
    );
}

/** Detalle de un resumen diario o baja: datos, archivos, consulta de CDR y comprobantes incluidos. */
export default function ResumenDetailDialog({ envioId, onClose, onChanged }: Props) {
    const canManage = useHasPermission(PERMISSIONS.ORDERS.UPDATE);
    const [resumen, setResumen] = useState<SunatEnvio | null>(null);
    const [loading, setLoading] = useState(false);
    const [checking, setChecking] = useState(false);
    const [notice, setNotice] = useState<Notice | null>(null);

    const load = useCallback(async (id: number) => {
        setLoading(true);
        try {
            setResumen(await ComprobanteService.summary(id));
        } catch {
            setNotice({ severity: "error", text: "No se pudo cargar el resumen." });
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        setNotice(null);
        setResumen(null);
        if (envioId != null) void load(envioId);
    }, [envioId, load]);

    const handleCheck = async () => {
        if (!resumen) return;
        setChecking(true);
        setNotice(null);
        try {
            const r = await ComprobanteService.checkSummary(resumen.id);
            setResumen(r.resumen);
            setNotice({
                severity: r.estado === "ACEPTADO" ? "success" : r.estado === "RECHAZADO" ? "error" : "warning",
                text: r.mensaje,
            });
            onChanged?.();
        } catch {
            setNotice({ severity: "error", text: "No se pudo consultar a SUNAT. Intenta de nuevo en unos minutos." });
        } finally {
            setChecking(false);
        }
    };

    const download = async (kind: "xml" | "cdr") => {
        if (!resumen) return;
        try {
            const base = resumen.nombre ?? `resumen-${resumen.id}`;
            await ComprobanteService.downloadSummary(resumen.id, kind, kind === "xml" ? `${base}.xml` : `R-${base}.zip`);
        } catch {
            setNotice({ severity: "error", text: `No se pudo descargar el ${kind.toUpperCase()}.` });
        }
    };

    const esBaja = resumen?.tipo === "BAJA";

    return (
        <Dialog open={envioId != null} onClose={onClose} maxWidth="md" fullWidth scroll="paper">
            <DialogTitle sx={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                <Typography component="span" variant="h6" fontWeight={700}>
                    {resumen ? ENVIO_TIPO_LABEL[resumen.tipo] : "Resumen"}
                </Typography>
                <IconButton onClick={onClose} aria-label="Cerrar"><CloseRoundedIcon /></IconButton>
            </DialogTitle>
            <DialogContent dividers>
                {notice && (
                    <Alert severity={notice.severity} onClose={() => setNotice(null)} sx={{ mb: 2 }}>{notice.text}</Alert>
                )}
                {loading && !resumen ? (
                    <Box sx={{ display: "flex", justifyContent: "center", py: 4 }}><CircularProgress /></Box>
                ) : resumen ? (
                    <>
                        <Paper variant="outlined" sx={{ p: 2, mb: 2 }}>
                            <Grid container spacing={2}>
                                <Grid size={{ xs: 12, sm: 6 }}>
                                    <Field label="Nombre"><code>{resumen.nombre ?? "—"}</code></Field>
                                </Grid>
                                <Grid size={{ xs: 6, sm: 3 }}>
                                    <Field label="Correlativo">{resumen.correlativo}</Field>
                                </Grid>
                                <Grid size={{ xs: 6, sm: 3 }}>
                                    <Field label="Estado">
                                        <Chip size="small" color={ENVIO_ESTADO_COLOR[resumen.estado]} label={resumen.estado} />
                                    </Field>
                                </Grid>
                                <Grid size={{ xs: 6, sm: 3 }}>
                                    <Field label={esBaja ? "Fecha de las facturas" : "Fecha de las boletas"}>{fmtDay(resumen.fechaGeneracion)}</Field>
                                </Grid>
                                <Grid size={{ xs: 6, sm: 3 }}>
                                    <Field label="Enviado">{formatDateTime(resumen.createdAt)}</Field>
                                </Grid>
                                <Grid size={{ xs: 6, sm: 3 }}>
                                    <Field label="Código SUNAT">{resumen.codigoSunat ?? "—"}</Field>
                                </Grid>
                                <Grid size={{ xs: 6, sm: 3 }}>
                                    <Field label="Ticket">{resumen.ticket ?? "—"}</Field>
                                </Grid>
                            </Grid>
                            {resumen.descripcionSunat && (
                                <Alert severity="info" icon={false} sx={{ mt: 2 }}>
                                    <strong>Descripción SUNAT:</strong> {resumen.descripcionSunat}
                                </Alert>
                            )}
                            <Box sx={{ display: "flex", gap: 1, mt: 2, flexWrap: "wrap" }}>
                                {resumen.tieneXml && (
                                    <Button size="small" variant="outlined" startIcon={<CodeRoundedIcon />} onClick={() => void download("xml")}>
                                        Descargar XML
                                    </Button>
                                )}
                                {resumen.tieneCdr && (
                                    <Button size="small" variant="outlined" startIcon={<FolderZipRoundedIcon />} onClick={() => void download("cdr")}>
                                        Descargar CDR
                                    </Button>
                                )}
                                {canManage && resumen.estado === "ENVIADO" && resumen.ticket && (
                                    <Button
                                        size="small"
                                        variant="contained"
                                        color="warning"
                                        startIcon={checking ? <CircularProgress size={16} color="inherit" /> : <SyncRoundedIcon />}
                                        disabled={checking}
                                        onClick={() => void handleCheck()}
                                    >
                                        {checking ? "Consultando..." : "Consultar CDR en SUNAT"}
                                    </Button>
                                )}
                            </Box>
                        </Paper>

                        <Typography variant="subtitle1" fontWeight={700} sx={{ mb: 1 }}>
                            {esBaja ? "Facturas incluidas" : "Boletas incluidas"}{" "}
                            <Chip size="small" label={resumen.comprobantes?.length ?? 0} />
                        </Typography>
                        <TableContainer component={Paper} variant="outlined">
                            <Table size="small">
                                <TableHead>
                                    <TableRow>
                                        <TableCell>Serie-Correlativo</TableCell>
                                        <TableCell>Cliente</TableCell>
                                        <TableCell>Doc.</TableCell>
                                        <TableCell align="right">Subtotal</TableCell>
                                        <TableCell align="right">IGV</TableCell>
                                        <TableCell align="right">Total</TableCell>
                                        <TableCell>Estado</TableCell>
                                    </TableRow>
                                </TableHead>
                                <TableBody>
                                    {(resumen.comprobantes ?? []).length === 0 && (
                                        <TableRow>
                                            <TableCell colSpan={7} align="center">
                                                <Typography variant="body2" color="text.secondary">Sin comprobantes vinculados.</Typography>
                                            </TableCell>
                                        </TableRow>
                                    )}
                                    {(resumen.comprobantes ?? []).map((c) => (
                                        <TableRow key={c.id}>
                                            <TableCell><code>{c.numero}</code></TableCell>
                                            <TableCell>{c.clienteNombre ?? "—"}</TableCell>
                                            <TableCell>
                                                {DOC_TIPO_CLIENTE[c.clienteTipoDoc ?? "0"] ?? "—"} {c.clienteNumero ?? ""}
                                            </TableCell>
                                            <TableCell align="right">{currency(c.subtotal)}</TableCell>
                                            <TableCell align="right">{currency(c.igv)}</TableCell>
                                            <TableCell align="right"><strong>{currency(c.total)}</strong></TableCell>
                                            <TableCell>
                                                <Chip size="small" color={COMPROBANTE_COLOR[c.estado]} label={COMPROBANTE_LABEL[c.estado]} />
                                            </TableCell>
                                        </TableRow>
                                    ))}
                                </TableBody>
                                {(resumen.comprobantes ?? []).length > 0 && (
                                    <TableFooter>
                                        <TableRow>
                                            <TableCell colSpan={5} align="right"><strong>Total</strong></TableCell>
                                            <TableCell align="right"><strong>{currency(resumen.total)}</strong></TableCell>
                                            <TableCell />
                                        </TableRow>
                                    </TableFooter>
                                )}
                            </Table>
                        </TableContainer>
                    </>
                ) : null}
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose}>Cerrar</Button>
            </DialogActions>
        </Dialog>
    );
}
