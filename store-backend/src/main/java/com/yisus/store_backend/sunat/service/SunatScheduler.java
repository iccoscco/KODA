package com.yisus.store_backend.sunat.service;

import com.yisus.store_backend.sunat.config.SunatProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Tareas periódicas de facturación electrónica (todas en hora de Lima). */
@Component
// En la caja instalada (perfil edge) el resumen diario y el seguimiento los hace la nube.
@org.springframework.context.annotation.Profile("!edge")
@RequiredArgsConstructor
@Slf4j
public class SunatScheduler {

    private final SunatEmissionService emission;
    private final SunatProperties props;

    /** Resumen diario de boletas pendientes. */
    @Scheduled(cron = "${sunat.resumen-cron:0 0 23 * * *}", zone = "America/Lima")
    public void resumenDiario() {
        if (!props.isEnabled()) return;
        // Como el cron de jyza: sin nadie esperando, se consulta el ticket ~2 minutos
        // y se reintenta 3 veces si SUNAT está ocupada (0135).
        emission.enviarResumenDiario(6, 3)
                .forEach(r -> log.info("Resumen diario: [{}] {} ({} boletas)", r.estado(), r.mensaje(), r.cantidad()));
    }

    /** Consulta de tickets (resumen/baja) y reintento de pendientes. */
    @Scheduled(fixedDelayString = "${sunat.poll-interval-ms:300000}", initialDelay = 60_000)
    public void seguimiento() {
        if (!props.isEnabled()) return;
        emission.consultarEnvios();
        emission.reintentarPendientes();
    }
}
