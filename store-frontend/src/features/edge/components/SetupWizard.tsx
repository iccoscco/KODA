'use client';

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
    Alert,
    Box,
    Button,
    Checkbox,
    CircularProgress,
    FormControlLabel,
    List,
    ListItemButton,
    ListItemText,
    TextField,
    Typography,
} from "@mui/material";
import PointOfSaleRoundedIcon from "@mui/icons-material/PointOfSaleRounded";
import ThemeToggle from "@/shared/components/themeToggle";
import {
    EdgeService,
    edgeErrorMessage,
    type CashRegisterOption,
    type SetupCredentials,
} from "@/features/edge/services/edge.service";

/**
 * Primera configuración de la caja instalada: se conecta a la nube con un administrador,
 * elige qué caja es este equipo y descarga catálogo, usuarios y configuración.
 */
export default function SetupWizard() {
    const router = useRouter();
    const [creds, setCreds] = useState<SetupCredentials>({ cloudUrl: "", email: "", password: "" });
    const [deviceName, setDeviceName] = useState("");
    const [options, setOptions] = useState<CashRegisterOption[] | null>(null);
    const [selected, setSelected] = useState<number | null>(null);
    const [replace, setReplace] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    // Si ya está vinculada, no hay nada que hacer aquí.
    useEffect(() => {
        EdgeService.status()
            .then((s) => { if (s.registered) router.replace("/login"); })
            .catch(() => { /* el backend local aún arranca */ });
    }, [router]);

    const findRegisters = async () => {
        setBusy(true);
        setError(null);
        try {
            const list = await EdgeService.cashRegisters(creds);
            setOptions(list);
            setSelected(list.length === 1 ? list[0].id : null);
            if (list.length === 0) setError("Este usuario no tiene cajas disponibles.");
        } catch (e) {
            setError(edgeErrorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    const link = async () => {
        if (selected == null) return;
        setBusy(true);
        setError(null);
        try {
            await EdgeService.setup(creds, selected, deviceName.trim(), replace);
            router.replace("/login");
        } catch (e) {
            setError(edgeErrorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    const chosen = options?.find((o) => o.id === selected);
    const canSearch = creds.cloudUrl.trim() && creds.email.trim() && creds.password;

    return (
        <Box sx={{ display: "flex", justifyContent: "center", alignItems: "center", minHeight: "100vh", bgcolor: "background.default" }}>
            <ThemeToggle floating />
            <Box
                sx={{
                    width: { xs: "92%", sm: 480 },
                    bgcolor: "background.card",
                    borderRadius: 3,
                    p: { xs: 3, sm: 5 },
                    boxShadow: 8,
                    display: "flex",
                    flexDirection: "column",
                    gap: 2,
                }}
            >
                <Box sx={{ display: "flex", alignItems: "center", gap: 1.5 }}>
                    <PointOfSaleRoundedIcon color="primary" sx={{ fontSize: 36 }} />
                    <Box>
                        <Typography variant="h6" fontWeight={700}>Configurar esta caja</Typography>
                        <Typography variant="body2" color="text.secondary">
                            Solo se hace una vez. Necesita internet y un administrador.
                        </Typography>
                    </Box>
                </Box>

                {error && <Alert severity="error">{error}</Alert>}

                {!options ? (
                    <>
                        <TextField
                            label="Dirección del sistema web"
                            placeholder="https://mitienda.com"
                            value={creds.cloudUrl}
                            onChange={(e) => setCreds({ ...creds, cloudUrl: e.target.value })}
                            fullWidth
                            autoFocus
                        />
                        <TextField
                            label="Correo del administrador"
                            type="email"
                            value={creds.email}
                            onChange={(e) => setCreds({ ...creds, email: e.target.value })}
                            fullWidth
                        />
                        <TextField
                            label="Contraseña"
                            type="password"
                            value={creds.password}
                            onChange={(e) => setCreds({ ...creds, password: e.target.value })}
                            onKeyDown={(e) => { if (e.key === "Enter" && canSearch) findRegisters(); }}
                            fullWidth
                        />
                        <Button variant="contained" size="large" disabled={!canSearch || busy} onClick={findRegisters}
                                startIcon={busy ? <CircularProgress size={18} color="inherit" /> : undefined}>
                            Continuar
                        </Button>
                    </>
                ) : (
                    <>
                        <Typography variant="subtitle2">¿Qué caja es este equipo?</Typography>
                        <List dense sx={{ border: 1, borderColor: "divider", borderRadius: 2, maxHeight: 260, overflowY: "auto" }}>
                            {options.map((o) => (
                                <ListItemButton key={o.id} selected={o.id === selected} onClick={() => setSelected(o.id)}>
                                    <ListItemText
                                        primary={o.name}
                                        secondary={`${o.sedeNombre}${o.vinculada ? " · ya vinculada a otro equipo" : ""}`}
                                    />
                                </ListItemButton>
                            ))}
                        </List>
                        {chosen?.vinculada && (
                            <FormControlLabel
                                control={<Checkbox checked={replace} onChange={(e) => setReplace(e.target.checked)} />}
                                label="Mover esta caja a este equipo (el otro dejará de sincronizar)"
                            />
                        )}
                        <TextField
                            label="Nombre de este equipo (opcional)"
                            placeholder="PC mostrador"
                            value={deviceName}
                            onChange={(e) => setDeviceName(e.target.value)}
                            fullWidth
                        />
                        <Box sx={{ display: "flex", gap: 1 }}>
                            <Button onClick={() => { setOptions(null); setError(null); }} disabled={busy}>Atrás</Button>
                            <Box sx={{ flexGrow: 1 }} />
                            <Button
                                variant="contained"
                                disabled={selected == null || busy || (chosen?.vinculada && !replace)}
                                onClick={link}
                                startIcon={busy ? <CircularProgress size={18} color="inherit" /> : undefined}
                            >
                                Vincular y descargar datos
                            </Button>
                        </Box>
                    </>
                )}
            </Box>
        </Box>
    );
}
