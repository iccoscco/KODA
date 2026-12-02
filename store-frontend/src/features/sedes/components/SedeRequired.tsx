"use client";

import { useEffect, useState, type ReactNode } from "react";
import { Box, Button, Card, CardContent, CircularProgress, Stack, Typography } from "@mui/material";
import StorefrontRoundedIcon from "@mui/icons-material/StorefrontRounded";
import { useAuthStore } from "@/store/auth.store";
import { useSedeStore } from "@/store/sede.store";
import { SedeService } from "../services/sedes.service";
import type { Sede } from "../types/sedesTypes";

interface Props {
    /** Qué se va a hacer en esta pantalla (para el mensaje). */
    action: string;
    children: ReactNode;
}

/**
 * Pantallas operativas (caja, ventas): el SUPERADMIN debe trabajar dentro de una sede.
 * Si tiene "Todas las sedes" seleccionado, se le pide elegir una aquí mismo.
 * Para los demás usuarios (siempre tienen su sede) muestra el contenido directamente.
 */
export default function SedeRequired({ action, children }: Props) {
    const user = useAuthStore((s) => s.user);
    const hydrated = useAuthStore((s) => s._hasHydrated);
    const selectedSedeId = useSedeStore((s) => s.selectedSedeId);
    const setSelectedSedeId = useSedeStore((s) => s.setSelectedSedeId);
    const [sedes, setSedes] = useState<Sede[] | null>(null);

    const needsChoice = hydrated && !!user?.superAdmin && selectedSedeId == null;

    useEffect(() => {
        if (!needsChoice) return;
        SedeService.list()
            .then((list) => setSedes(list.filter((s) => s.isActive)))
            .catch(() => setSedes([]));
    }, [needsChoice]);

    if (!needsChoice) return <>{children}</>;

    const choose = (id: number) => {
        setSelectedSedeId(id);
        window.location.reload();
    };

    return (
        <Box sx={{ display: "flex", justifyContent: "center", pt: { xs: 2, md: 6 } }}>
            <Card variant="outlined" sx={{ width: "100%", maxWidth: 520 }}>
                <CardContent sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
                    <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
                        <StorefrontRoundedIcon color="primary" />
                        <Typography variant="h6" fontWeight={700}>Elige una sede</Typography>
                    </Box>
                    <Typography variant="body2" color="text.secondary">
                        Estás viendo <strong>todas las sedes</strong>. Para {action} tienes que trabajar dentro de una sede.
                        También puedes cambiarla después desde el selector de la parte superior.
                    </Typography>
                    {sedes == null ? (
                        <Box sx={{ display: "flex", justifyContent: "center", py: 2 }}><CircularProgress size={24} /></Box>
                    ) : sedes.length === 0 ? (
                        <Typography variant="body2" color="error">No hay sedes activas. Crea una en el menú Sedes.</Typography>
                    ) : (
                        <Stack spacing={1}>
                            {sedes.map((s) => (
                                <Button
                                    key={s.id}
                                    variant="outlined"
                                    onClick={() => choose(s.id)}
                                    sx={{ justifyContent: "flex-start", textTransform: "none" }}
                                    startIcon={<StorefrontRoundedIcon />}
                                >
                                    <Box sx={{ textAlign: "left" }}>
                                        <Typography variant="body2" fontWeight={700}>{s.nombre}</Typography>
                                        {s.direccion && (
                                            <Typography variant="caption" color="text.secondary">{s.direccion}</Typography>
                                        )}
                                    </Box>
                                </Button>
                            ))}
                        </Stack>
                    )}
                </CardContent>
            </Card>
        </Box>
    );
}
