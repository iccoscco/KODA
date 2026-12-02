"use client";

import { useCallback, useEffect, useState } from "react";
import {
    Alert,
    Box,
    Button,
    Card,
    CardActions,
    CardHeader,
    CircularProgress,
    Dialog,
    DialogActions,
    DialogContent,
    DialogContentText,
    DialogTitle,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableFooter,
    TableHead,
    TableRow,
    Typography,
} from "@mui/material";
import SendRoundedIcon from "@mui/icons-material/SendRounded";
import LockRoundedIcon from "@mui/icons-material/LockRounded";
import { useHasPermission } from "@/shared/hooks/usePermission";
import { PERMISSIONS } from "@/shared/config/permissions";
import { ComprobanteService, type DailySummaryResult, type PendingDay } from "../../services/comprobante.service";
import { currency, DOC_TIPO_CLIENTE, fmtDay } from "./sunatFormat";

interface Props {
    /** Tras enviar: resultado y el resumen creado (para abrir su detalle). */
    onSent: (result: DailySummaryResult) => void;
}

/**
 * Boletas pendientes de resumen agrupadas por fecha (como "Resumen Diario — Confirmación" de jyza).
 * Cada fecha se envía como un resumen; solo se habilita la más antigua.
 */
export default function PendientesResumenView({ onSent }: Props) {
    const canManage = useHasPermission(PERMISSIONS.ORDERS.UPDATE);
    const [days, setDays] = useState<PendingDay[]>([]);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [confirm, setConfirm] = useState<PendingDay | null>(null);
    const [sending, setSending] = useState<string | null>(null);

    const load = useCallback(async () => {
        setLoading(true);
        setError(null);
        try {
            setDays(await ComprobanteService.pendingByDay());
        } catch {
            setError("No se pudieron cargar las boletas pendientes.");
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        void load();
    }, [load]);

    const handleSend = async (day: PendingDay) => {
        setConfirm(null);
        setSending(`${day.sedeId}-${day.fecha}`);
        setError(null);
        try {
            const r = await ComprobanteService.sendDailySummary(day.fecha, day.sedeId);
            onSent(r);
            await load();
        } catch {
            setError("No se pudo enviar el resumen a SUNAT. Las boletas siguen pendientes; intenta de nuevo en unos minutos.");
        } finally {
            setSending(null);
        }
    };

    if (loading && days.length === 0) {
        return <Box sx={{ display: "flex", justifyContent: "center", py: 4 }}><CircularProgress /></Box>;
    }

    const oldest = days[0]?.fecha;

    return (
        <Box>
            {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

            {days.length === 0 ? (
                <Alert severity="success">No hay boletas pendientes de resumen.</Alert>
            ) : (
                <Alert severity="info" sx={{ mb: 2 }}>
                    Hay boletas pendientes en <strong>{days.length}</strong> fecha(s). Cada fecha se envía como un resumen
                    independiente a SUNAT (hasta 100 boletas por envío) y <strong>no se puede deshacer</strong>.
                    Se envían en orden: primero la fecha más antigua.
                </Alert>
            )}

            {days.map((day) => (
                <Card key={`${day.sedeId}-${day.fecha}`} variant="outlined" sx={{ mb: 2 }}>
                    <CardHeader
                        sx={{ bgcolor: "action.hover", py: 1.25 }}
                        title={
                            <Typography variant="subtitle1" fontWeight={700}>
                                {day.sedeNombre ? `${day.sedeNombre} · ` : ""}Boletas del {fmtDay(day.fecha)} ({day.cantidad})
                            </Typography>
                        }
                        subheader={day.cantidad > day.enEsteEnvio
                            ? `Se enviarán ${day.enEsteEnvio} en este resumen; el resto en el siguiente envío de la misma fecha.`
                            : undefined}
                    />
                    <TableContainer>
                        <Table size="small">
                            <TableHead>
                                <TableRow>
                                    <TableCell>Serie-Correlativo</TableCell>
                                    <TableCell>Cliente</TableCell>
                                    <TableCell>Doc.</TableCell>
                                    <TableCell align="right">Total</TableCell>
                                </TableRow>
                            </TableHead>
                            <TableBody>
                                {day.boletas.map((b) => (
                                    <TableRow key={b.id}>
                                        <TableCell><code>{b.numero}</code></TableCell>
                                        <TableCell>{b.clienteNombre ?? "—"}</TableCell>
                                        <TableCell>{DOC_TIPO_CLIENTE[b.clienteTipoDoc ?? "0"] ?? "—"} {b.clienteNumero ?? ""}</TableCell>
                                        <TableCell align="right">{currency(b.total)}</TableCell>
                                    </TableRow>
                                ))}
                            </TableBody>
                            <TableFooter>
                                <TableRow>
                                    <TableCell colSpan={3} align="right"><strong>Total del día</strong></TableCell>
                                    <TableCell align="right"><strong>{currency(day.total)}</strong></TableCell>
                                </TableRow>
                            </TableFooter>
                        </Table>
                    </TableContainer>
                    {canManage && (
                        <CardActions sx={{ justifyContent: "flex-end", px: 2, py: 1.5 }}>
                            {day.puedeEnviar ? (
                                <Button
                                    variant="contained"
                                    color="success"
                                    startIcon={sending === `${day.sedeId}-${day.fecha}` ? <CircularProgress size={16} color="inherit" /> : <SendRoundedIcon />}
                                    disabled={sending !== null}
                                    onClick={() => setConfirm(day)}
                                >
                                    {sending === `${day.sedeId}-${day.fecha}` ? "Enviando..." : `Confirmar y enviar (${fmtDay(day.fecha)})`}
                                </Button>
                            ) : (
                                <Button variant="outlined" startIcon={<LockRoundedIcon />} disabled>
                                    Envía primero el del {fmtDay(days.find((d) => d.sedeId === day.sedeId)?.fecha ?? oldest)}
                                </Button>
                            )}
                        </CardActions>
                    )}
                </Card>
            ))}

            <Dialog open={confirm != null} onClose={() => setConfirm(null)} maxWidth="xs" fullWidth>
                <DialogTitle>Enviar resumen a SUNAT</DialogTitle>
                <DialogContent>
                    <DialogContentText>
                        Se enviarán <strong>{confirm?.enEsteEnvio}</strong> boleta(s) del <strong>{fmtDay(confirm?.fecha)}</strong> por{" "}
                        <strong>{currency(confirm?.total)}</strong> al ambiente de pruebas de SUNAT. Esta acción no se puede deshacer.
                    </DialogContentText>
                </DialogContent>
                <DialogActions>
                    <Button onClick={() => setConfirm(null)}>Cancelar</Button>
                    <Button variant="contained" color="success" onClick={() => confirm && void handleSend(confirm)}>
                        Confirmar y enviar
                    </Button>
                </DialogActions>
            </Dialog>
        </Box>
    );
}
