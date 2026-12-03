'use client';

import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { EdgeService } from "@/features/edge/services/edge.service";
import { IS_EDGE } from "@/shared/config/edge";

/** En la app instalada, si la caja aún no está vinculada, manda al asistente de configuración. */
export default function EdgeSetupRedirect() {
    const router = useRouter();
    useEffect(() => {
        if (!IS_EDGE) return;
        EdgeService.status()
            .then((s) => { if (!s.registered) router.replace("/setup"); })
            .catch(() => { /* backend local no disponible: el login mostrará el error */ });
    }, [router]);
    return null;
}
