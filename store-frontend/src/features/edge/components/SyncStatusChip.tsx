'use client';

import { useCallback, useEffect, useRef, useState } from "react";
import { Box, Button, Chip, CircularProgress, Divider, Popover, Typography } from "@mui/material";
import CloudDoneRoundedIcon from "@mui/icons-material/CloudDoneRounded";
import CloudOffRoundedIcon from "@mui/icons-material/CloudOffRounded";
import CloudSyncRoundedIcon from "@mui/icons-material/CloudSyncRounded";
import ErrorOutlineRoundedIcon from "@mui/icons-material/ErrorOutlineRounded";
import { EdgeService, edgeErrorMessage, type EdgeStatus } from "@/features/edge/services/edge.service";

const POLL_MS = 10_000;

function ago(iso: string | null): string {
    if (!iso) return "nunca";
    const s = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
    if (s < 60) return `hace ${s} s`;
    if (s < 3600) return `hace ${Math.round(s / 60)} min`;
    if (s < 86400) return `hace ${Math.round(s / 3600)} h`;
    return new Date(iso).toLocaleString();
}

/**
 * Estado de la sincronización de la caja instalada: en línea, sin internet (con cuántas
 * operaciones esperan subir) o con un error que hay que revisar.
 */
export default function SyncStatusChip() {
    const [status, setStatus] = useState<EdgeStatus | null>(null);
    const [syncing, setSyncing] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const anchor = useRef<HTMLDivElement | null>(null);
    const [open, setOpen] = useState(false);

    const refresh = useCallback(async () => {
        try {
            setStatus(await EdgeService.status());
            setError(null);
        } catch (e) {
            setError(edgeErrorMessage(e));
        }
    }, []);

    useEffect(() => {
        refresh();
        const t = setInterval(refresh, POLL_MS);
        return () => clearInterval(t);
    }, [refresh]);

    const syncNow = async () => {
        setSyncing(true);
        try {
            setStatus(await EdgeService.syncNow());
            setError(null);
        } catch (e) {
            setError(edgeErrorMessage(e));
        } finally {
            setSyncing(false);
        }
    };

    if (!status && !error) return null;

    const pending = status?.pending ?? 0;
    const rejected = !!status?.lastError && status.online;
    let label: string;
    let color: "success" | "warning" | "error";
    let icon: React.ReactElement;
    if (error || !status) {
        label = "Sin servidor local";
        color = "error";
        icon = <ErrorOutlineRoundedIcon />;
    } else if (rejected) {
        label = `Revisar sincronización${pending ? ` · ${pending}` : ""}`;
        color = "error";
        icon = <ErrorOutlineRoundedIcon />;
    } else if (!status.online) {
        label = pending ? `Sin internet · ${pending} por subir` : "Sin internet";
        color = "warning";
        icon = <CloudOffRoundedIcon />;
    } else if (pending > 0) {
        label = `Subiendo · ${pending}`;
        color = "success";
        icon = <CloudSyncRoundedIcon />;
    } else {
        label = "En línea";
        color = "success";
        icon = <CloudDoneRoundedIcon />;
    }

    return (
        <>
            <Box ref={anchor} sx={{ display: "flex" }}>
                <Chip
                    size="small"
                    variant="outlined"
                    color={color}
                    icon={icon}
                    label={label}
                    onClick={() => setOpen(true)}
                    sx={{ fontWeight: 600, maxWidth: { xs: 160, sm: 260 } }}
                />
            </Box>
            <Popover
                open={open}
                anchorEl={anchor.current}
                onClose={() => setOpen(false)}
                anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
                transformOrigin={{ vertical: "top", horizontal: "right" }}
            >
                <Box sx={{ p: 2, width: 320, display: "flex", flexDirection: "column", gap: 1 }}>
                    <Typography variant="subtitle2" fontWeight={700}>Sincronización con la nube</Typography>
                    <Typography variant="body2" color="text.secondary">
                        La caja guarda todo en este equipo y lo sube a la nube cuando hay internet.
                        Puedes seguir vendiendo aunque no haya conexión.
                    </Typography>
                    <Divider />
                    <Typography variant="body2">Operaciones por subir: <b>{pending}</b></Typography>
                    <Typography variant="body2">Último envío: {ago(status?.lastPushAt ?? null)}</Typography>
                    <Typography variant="body2">Última descarga de catálogo: {ago(status?.lastPullAt ?? null)}</Typography>
                    {(error || status?.lastError) && (
                        <Typography variant="body2" color={rejected || error ? "error" : "warning.main"} sx={{ wordBreak: "break-word" }}>
                            {error ?? status?.lastError}
                        </Typography>
                    )}
                    <Button
                        variant="contained"
                        size="small"
                        onClick={syncNow}
                        disabled={syncing}
                        startIcon={syncing ? <CircularProgress size={16} color="inherit" /> : <CloudSyncRoundedIcon />}
                    >
                        Sincronizar ahora
                    </Button>
                </Box>
            </Popover>
        </>
    );
}
