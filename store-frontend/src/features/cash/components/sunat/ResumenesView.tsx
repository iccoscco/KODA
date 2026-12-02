"use client";

import { useCallback, useEffect, useState } from "react";
import {
    Alert,
    Box,
    Chip,
    CircularProgress,
    IconButton,
    Paper,
    Table,
    TableBody,
    TableCell,
    TableContainer,
    TableHead,
    TableRow,
    Tooltip,
    Typography,
} from "@mui/material";
import VisibilityRoundedIcon from "@mui/icons-material/VisibilityRounded";
import RefreshRoundedIcon from "@mui/icons-material/RefreshRounded";
import { formatDateTime } from "@/shared/utils/dateFormat";
import { ComprobanteService, type SunatEnvio } from "../../services/comprobante.service";
import { ENVIO_ESTADO_COLOR, ENVIO_TIPO_LABEL, fmtDay } from "./sunatFormat";
import ResumenDetailDialog from "./ResumenDetailDialog";

interface Props {
    /** Abrir directamente este resumen (por ejemplo, el que se acaba de enviar). */
    openId?: number | null;
    onOpened?: () => void;
}

/** Resúmenes diarios y bajas enviados a SUNAT (como "Resúmenes Diarios" de jyza). */
export default function ResumenesView({ openId, onOpened }: Props) {
    const [rows, setRows] = useState<SunatEnvio[]>([]);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [selected, setSelected] = useState<number | null>(null);

    const load = useCallback(async () => {
        setLoading(true);
        setError(null);
        try {
            setRows(await ComprobanteService.summaries());
        } catch {
            setError("No se pudieron cargar los resúmenes.");
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        void load();
    }, [load]);

    useEffect(() => {
        if (openId != null) {
            setSelected(openId);
            onOpened?.();
        }
    }, [openId, onOpened]);

    return (
        <Box>
            <Box sx={{ display: "flex", alignItems: "center", gap: 1, mb: 1.5 }}>
                <Typography variant="body2" color="text.secondary" sx={{ flex: 1 }}>
                    Cada resumen informa a SUNAT varias boletas de un mismo día. Si quedó &quot;ENVIADO&quot;, ábrelo y consulta su CDR.
                </Typography>
                <Tooltip title="Actualizar">
                    <span>
                        <IconButton onClick={() => void load()} disabled={loading} aria-label="Actualizar">
                            {loading ? <CircularProgress size={20} /> : <RefreshRoundedIcon />}
                        </IconButton>
                    </span>
                </Tooltip>
            </Box>
            {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

            <TableContainer component={Paper} variant="outlined">
                <Table size="small">
                    <TableHead>
                        <TableRow>
                            <TableCell>Nombre</TableCell>
                            <TableCell>Sede</TableCell>
                            <TableCell>Tipo</TableCell>
                            <TableCell>Fecha</TableCell>
                            <TableCell>Enviado</TableCell>
                            <TableCell align="center">Comprob.</TableCell>
                            <TableCell>Ticket</TableCell>
                            <TableCell>Estado</TableCell>
                            <TableCell>Código</TableCell>
                            <TableCell align="center">Ver</TableCell>
                        </TableRow>
                    </TableHead>
                    <TableBody>
                        {rows.length === 0 && !loading && (
                            <TableRow>
                                <TableCell colSpan={10} align="center" sx={{ py: 4 }}>
                                    <Typography variant="body2" color="text.secondary">Aún no se envió ningún resumen.</Typography>
                                </TableCell>
                            </TableRow>
                        )}
                        {rows.map((r) => (
                            <TableRow key={r.id} hover>
                                <TableCell><code>{r.nombre ?? "—"}</code></TableCell>
                                <TableCell>{r.sedeNombre ?? "—"}</TableCell>
                                <TableCell>{ENVIO_TIPO_LABEL[r.tipo]}</TableCell>
                                <TableCell>{fmtDay(r.fechaGeneracion)}</TableCell>
                                <TableCell sx={{ whiteSpace: "nowrap" }}>{formatDateTime(r.createdAt)}</TableCell>
                                <TableCell align="center">{r.cantidad}</TableCell>
                                <TableCell>
                                    <Typography variant="caption" color="text.secondary" sx={{ fontFamily: "monospace" }}>{r.ticket ?? "—"}</Typography>
                                </TableCell>
                                <TableCell><Chip size="small" color={ENVIO_ESTADO_COLOR[r.estado]} label={r.estado} /></TableCell>
                                <TableCell>{r.codigoSunat ?? "—"}</TableCell>
                                <TableCell align="center">
                                    <IconButton size="small" color="primary" onClick={() => setSelected(r.id)} aria-label="Ver detalle">
                                        <VisibilityRoundedIcon fontSize="small" />
                                    </IconButton>
                                </TableCell>
                            </TableRow>
                        ))}
                    </TableBody>
                </Table>
            </TableContainer>

            <ResumenDetailDialog envioId={selected} onClose={() => setSelected(null)} onChanged={() => void load()} />
        </Box>
    );
}
