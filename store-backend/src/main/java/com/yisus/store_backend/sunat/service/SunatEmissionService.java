package com.yisus.store_backend.sunat.service;

import com.yisus.store_backend.sunat.model.*;
import com.yisus.store_backend.sunat.repository.ComprobanteRepository;
import com.yisus.store_backend.sunat.repository.SunatEnvioRepository;
import com.yisus.store_backend.sunat.service.ComprobanteService.AnulacionRequestedEvent;
import com.yisus.store_backend.sunat.service.ComprobanteService.FacturaCreatedEvent;
import com.yisus.store_backend.sunat.service.ComprobanteService.Line;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Comunicación con SUNAT a través de sunat-service. Nunca se ejecuta dentro de la
 * transacción de la venta: si SUNAT no responde, el comprobante queda pendiente y se reintenta.
 */
@Service
@Slf4j
public class SunatEmissionService {

    private final ComprobanteRepository comprobanteRepository;
    private final SunatEnvioRepository envioRepository;
    private final SunatClient client;
    private final SunatFileStore files;
    private final TransactionTemplate tx;

    /**
     * En la caja instalada (perfil edge) no se habla con SUNAT: el comprobante queda
     * pendiente y lo envía la nube cuando la venta llega por sincronización.
     */
    @org.springframework.beans.factory.annotation.Value("${sunat.dispatch-enabled:true}")
    private boolean dispatchEnabled = true;

    /** Evita enviar dos veces el mismo comprobante si coinciden evento y reintento. */
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public SunatEmissionService(ComprobanteRepository comprobanteRepository,
                                SunatEnvioRepository envioRepository,
                                SunatClient client,
                                SunatFileStore files,
                                PlatformTransactionManager txManager) {
        this.comprobanteRepository = comprobanteRepository;
        this.envioRepository = envioRepository;
        this.client = client;
        this.files = files;
        this.tx = new TransactionTemplate(txManager);
    }

    // ── Eventos (después de confirmar la venta) ──────────────────────────────

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFacturaCreated(FacturaCreatedEvent event) {
        if (!dispatchEnabled) return;
        emitirFactura(event.comprobanteId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAnulacionRequested(AnulacionRequestedEvent event) {
        if (!dispatchEnabled) return;
        solicitarAnulacion(event.comprobanteId());
    }

    // ── Factura (envío inmediato) ────────────────────────────────────────────

    public void emitirFactura(Long id) {
        if (!inFlight.add(id)) {
            return;
        }
        try {
            Map<String, Object> req = tx.execute(s -> {
                Comprobante c = comprobanteRepository.findById(id).orElseThrow();
                boolean enviable = c.getTipoDoc() == DocumentType.FACTURA
                        && (c.getEstado() == ComprobanteStatus.PENDIENTE_SUNAT
                        || c.getEstado() == ComprobanteStatus.RECHAZADO);
                return enviable ? buildInvoiceRequest(c) : null;
            });
            if (req == null) {
                return;
            }

            Map<String, Object> res;
            try {
                res = client.post("/invoice", req);
            } catch (SunatUnavailableException e) {
                markPending(id, "Sin respuesta de SUNAT, se reintentará: " + e.getMessage());
                return;
            }

            tx.executeWithoutResult(s -> {
                Comprobante c = comprobanteRepository.findById(id).orElseThrow();
                String nombre = str(res, "nombre");
                c.setXmlPath(files.saveBase64("xml", nombre + ".xml", str(res, "xml")));
                c.setHashXml(str(res, "hash"));
                c.setEnviadoSunatAt(LocalDateTime.now());
                c.setCodigoSunat(str(res, "code"));
                c.setDescripcionSunat(truncate(str(res, "description")));
                if (bool(res, "success") && bool(res, "aceptado")) {
                    c.setEstado(ComprobanteStatus.ACEPTADO);
                    c.setCdrPath(files.saveBase64("cdr", "R-" + nombre + ".zip", str(res, "cdr")));
                } else {
                    c.setEstado(ComprobanteStatus.RECHAZADO);
                }
                comprobanteRepository.save(c);
                log.info("Factura {} -> {} ({})", c.getNumero(), c.getEstado(), c.getCodigoSunat());
            });
        } catch (RuntimeException e) {
            log.error("Error emitiendo la factura {}", id, e);
            markPending(id, "Error interno al emitir: " + e.getMessage());
        } finally {
            inFlight.remove(id);
        }
    }

    private void markPending(Long id, String message) {
        tx.executeWithoutResult(s -> comprobanteRepository.findById(id).ifPresent(c -> {
            c.setDescripcionSunat(truncate(message));
            comprobanteRepository.save(c);
        }));
    }

    private Map<String, Object> buildInvoiceRequest(Comprobante c) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Line l : ComprobanteService.computeLines(c.getOrder())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("codigo", l.codigo());
            m.put("unidad", "NIU");
            m.put("descripcion", l.descripcion());
            m.put("cantidad", l.cantidad());
            m.put("valorUnitario", l.valorUnitario());
            m.put("baseIgv", l.base());
            m.put("igv", l.igv());
            m.put("total", l.total());
            m.put("tipAfeIgv", "10");
            items.add(m);
        }
        Map<String, Object> cliente = new LinkedHashMap<>();
        cliente.put("tipoDoc", c.getClienteTipoDoc());
        cliente.put("numero", c.getClienteNumero());
        cliente.put("nombre", c.getClienteNombre());

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("tipoDoc", c.getTipoDoc().getSunatCode());
        req.put("serie", c.getSerie());
        req.put("correlativo", String.valueOf(c.getCorrelativo()));
        req.put("fechaEmision", c.getFechaEmision().toString());
        req.put("codLocal", c.getSede() != null ? c.getSede().getCodigoEstablecimiento() : "0000");
        req.put("cliente", cliente);
        req.put("items", items);
        return req;
    }

    // ── Resumen diario de boletas (mismas reglas que jyza: ResumenDiarioService) ──

    /** Máximo de boletas por resumen (igual que jyza). */
    private static final int MAX_BOLETAS = 100;
    /** SUNAT no pudo encolar el resumen: no se guarda nada y se reintenta. */
    private static final String SUNAT_OCUPADA = "0135";

    /**
     * Resultado de un envío de resumen.
     * estado: ACEPTADO | ENVIADO (sin respuesta aún) | RECHAZADO | REINTENTAR | SIN_BOLETAS
     */
    public record ResumenResult(String estado, String mensaje, int cantidad, Long envioId) {
        public ResumenResult(String estado, String mensaje, int cantidad) {
            this(estado, mensaje, cantidad, null);
        }
    }

    private enum Verdict { ACEPTADO, RECHAZADO, PENDIENTE }

    /**
     * Envía las boletas pendientes de la fecha más antigua a la más reciente, en tandas de
     * {@value #MAX_BOLETAS}. Se detiene ante el primer problema para no saltarse un día
     * (las fechas siguientes se envían en la próxima ejecución).
     *
     * @param intentosConsulta veces que se consulta el ticket si SUNAT aún no responde
     *                         (botón: 1; envío nocturno: 6, unos 2 minutos)
     * @param reintentosOcupada reintentos si SUNAT está ocupada (0135), esperando 60 s
     */
    public List<ResumenResult> enviarResumenDiario(int intentosConsulta, int reintentosOcupada) {
        LocalDate hoy = LocalDate.now(ComprobanteService.LIMA);
        List<Comprobante> pendientes = tx.execute(s ->
                comprobanteRepository.findByTipoDocAndEstadoOrderByFechaEmisionAscCorrelativoAsc(
                        DocumentType.BOLETA, ComprobanteStatus.PENDIENTE_RESUMEN));
        List<ResumenResult> resultados = new ArrayList<>();
        if (pendientes == null || pendientes.isEmpty()) {
            resultados.add(new ResumenResult("SIN_BOLETAS", "No hay boletas pendientes de resumen.", 0));
            return resultados;
        }

        // Cada sede se envía por separado (su resumen lleva su sede), de su fecha más antigua a la más reciente.
        Map<Long, TreeMap<LocalDate, List<Long>>> porSede = new TreeMap<>();
        for (Comprobante c : pendientes) {
            if (c.getFechaEmision().isAfter(hoy)) continue;
            long sedeKey = c.getSede() != null ? c.getSede().getId() : 0L;
            porSede.computeIfAbsent(sedeKey, k -> new TreeMap<>())
                    .computeIfAbsent(c.getFechaEmision(), k -> new ArrayList<>()).add(c.getId());
        }
        sedes:
        for (TreeMap<LocalDate, List<Long>> porFecha : porSede.values())
        for (Map.Entry<LocalDate, List<Long>> e : porFecha.entrySet()) {
            List<Long> ids = e.getValue();
            for (int i = 0; i < ids.size(); i += MAX_BOLETAS) {
                List<Long> tanda = ids.subList(i, Math.min(i + MAX_BOLETAS, ids.size()));
                ResumenResult r = enviarResumen(e.getKey(), tanda, EnvioType.RESUMEN, "1", intentosConsulta);
                int ocupada = reintentosOcupada;
                while ("REINTENTAR".equals(r.estado()) && ocupada-- > 0) {
                    sleepSeconds(60);
                    r = enviarResumen(e.getKey(), tanda, EnvioType.RESUMEN, "1", intentosConsulta);
                }
                resultados.add(r);
                log.info("Resumen boletas del {}: [{}] {}", e.getKey(), r.estado(), r.mensaje());
                if (!"ACEPTADO".equals(r.estado()) && !"ENVIADO".equals(r.estado())) {
                    continue sedes; // RECHAZADO / REINTENTAR: no seguir con fechas posteriores de esta sede
                }
            }
        }
        return resultados;
    }

    /**
     * Botón "Confirmar y enviar" de una fecha (como jyza): envía hasta {@value #MAX_BOLETAS}
     * boletas pendientes de esa fecha. Bloqueado si queda una fecha anterior sin enviar.
     */
    public ResumenResult enviarResumenFecha(LocalDate fecha, Long sedeId) {
        List<Comprobante> pendientes = tx.execute(s ->
                comprobanteRepository.findByTipoDocAndEstadoOrderByFechaEmisionAscCorrelativoAsc(
                        DocumentType.BOLETA, ComprobanteStatus.PENDIENTE_RESUMEN).stream()
                        .filter(c -> c.getSede() != null && c.getSede().getId().equals(sedeId))
                        .toList());
        if (pendientes == null || pendientes.isEmpty()) {
            return new ResumenResult("SIN_BOLETAS", "No hay boletas pendientes de resumen.", 0);
        }
        LocalDate masAntigua = pendientes.get(0).getFechaEmision();
        if (masAntigua.isBefore(fecha)) {
            return new ResumenResult("BLOQUEADO", "Debes enviar primero el resumen del "
                    + masAntigua.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + " antes de enviar este.", 0);
        }
        List<Long> ids = pendientes.stream()
                .filter(c -> c.getFechaEmision().equals(fecha))
                .limit(MAX_BOLETAS)
                .map(Comprobante::getId)
                .toList();
        if (ids.isEmpty()) {
            return new ResumenResult("SIN_BOLETAS", "No hay boletas pendientes de resumen para esa fecha.", 0);
        }
        return enviarResumen(fecha, ids, EnvioType.RESUMEN, "1", 1);
    }

    /** Botón "Consultar CDR en SUNAT" de un resumen o baja (como jyza: se puede repetir sin riesgo). */
    public ResumenResult consultarResumen(Long envioId) {
        SunatEnvio envio = tx.execute(s -> envioRepository.findById(envioId).orElse(null));
        if (envio == null) {
            throw new IllegalArgumentException("Resumen no encontrado");
        }
        if (envio.getTicket() == null || envio.getTicket().isBlank()) {
            return new ResumenResult("SIN_TICKET", "El resumen no tiene ticket.", 0, envioId);
        }
        if (envio.getEstado() == EnvioStatus.ACEPTADO) {
            return new ResumenResult("ACEPTADO", "Este resumen ya fue aceptado por SUNAT.", 0, envioId);
        }
        Verdict v;
        try {
            v = consultarEnvio(envioId);
        } catch (SunatUnavailableException e) {
            return new ResumenResult("ENVIADO", "No se pudo obtener respuesta de SUNAT. El resumen sigue como ENVIADO: "
                    + "vuelve a consultar en unos minutos.", 0, envioId);
        }
        boolean anulacion = envio.getTipo() != EnvioType.RESUMEN;
        return switch (v) {
            case ACEPTADO -> new ResumenResult("ACEPTADO", anulacion
                    ? "Anulación aceptada por SUNAT." : "Resumen aceptado por SUNAT.", 0, envioId);
            case RECHAZADO -> new ResumenResult("RECHAZADO", anulacion
                    ? "SUNAT rechazó la anulación: los comprobantes siguen vigentes."
                    : "SUNAT rechazó el resumen: sus boletas volvieron a pendientes para reenviarlas.", 0, envioId);
            case PENDIENTE -> new ResumenResult("ENVIADO",
                    "SUNAT aún no devuelve el resultado. El resumen sigue como ENVIADO: vuelve a consultar más tarde.", 0, envioId);
        };
    }

    /**
     * Envía un resumen (RC) y consulta su ticket enseguida. {@code estado} "1" informa
     * boletas; "3" las anula.
     */
    private ResumenResult enviarResumen(LocalDate fechaGeneracion, List<Long> comprobanteIds, EnvioType tipo,
                                        String estado, int intentosConsulta) {
        LocalDate hoy = LocalDate.now(ComprobanteService.LIMA);
        boolean anulacion = tipo == EnvioType.ANULACION_BOLETAS;

        record Prepared(Long envioId, Map<String, Object> request) {}
        Prepared prepared = tx.execute(s -> {
            List<Comprobante> boletas = comprobanteRepository.findAllById(comprobanteIds);
            SunatEnvio nuevo = newEnvio(tipo, "RC", hoy, fechaGeneracion);
            nuevo.setSede(boletas.isEmpty() ? null : boletas.get(0).getSede());
            SunatEnvio envio = envioRepository.saveAndFlush(nuevo);

            List<Map<String, Object>> detalles = new ArrayList<>();
            for (Comprobante b : boletas) {
                // Igual que jyza: el desglose debe cuadrar con el total de la boleta.
                if (b.getSubtotal().add(b.getIgv()).subtract(b.getTotal()).abs().compareTo(new BigDecimal("0.01")) > 0) {
                    throw new IllegalStateException("Los importes tributarios no coinciden en la boleta " + b.getNumero());
                }
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("serie", b.getSerie());
                d.put("correlativo", b.getCorrelativo());
                d.put("estado", estado);
                d.put("clienteTipo", b.getClienteTipoDoc());
                d.put("clienteNumero", b.getClienteNumero());
                d.put("total", b.getTotal());
                d.put("gravada", b.getSubtotal());
                d.put("exonerada", BigDecimal.ZERO);
                d.put("igv", b.getIgv());
                detalles.add(d);
            }
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("fechaGeneracion", fechaGeneracion.toString());
            req.put("fechaResumen", hoy.toString());
            req.put("correlativo", envio.getCorrelativo());
            req.put("boletas", detalles);
            return new Prepared(envio.getId(), req);
        });
        int cantidad = comprobanteIds.size();

        Map<String, Object> res;
        try {
            res = client.post("/summary", prepared.request());
        } catch (SunatUnavailableException ex) {
            // Como jyza: queda registro del intento (el correlativo NO se reutiliza, por si SUNAT
            // sí lo recibió) y las boletas no se tocan: siguen pendientes.
            tx.executeWithoutResult(s -> envioRepository.findById(prepared.envioId()).ifPresent(e -> {
                e.setEstado(EnvioStatus.RECHAZADO);
                e.setCodigoSunat("SIN_RESPUESTA");
                e.setDescripcionSunat(truncate("No se pudo comunicar con SUNAT: " + ex.getMessage()));
                envioRepository.save(e);
            }));
            return new ResumenResult("REINTENTAR",
                    "SUNAT no respondió. Las boletas siguen pendientes; intenta de nuevo en unos minutos.", cantidad);
        }

        if (!bool(res, "success")) {
            String code = str(res, "code");
            String desc = str(res, "description");
            if (SUNAT_OCUPADA.equals(code)) {
                // SUNAT no encoló nada: no se guarda el intento y el correlativo se puede reutilizar.
                tx.executeWithoutResult(s -> envioRepository.deleteById(prepared.envioId()));
                return new ResumenResult("REINTENTAR",
                        "SUNAT no pudo encolar el resumen ahora (0135). Reintenta en unos minutos.", cantidad);
            }
            tx.executeWithoutResult(s -> {
                SunatEnvio envio = envioRepository.findById(prepared.envioId()).orElseThrow();
                String nombre = str(res, "nombre");
                envio.setNombre(nombre);
                envio.setXmlPath(files.saveBase64("xml", nombre + ".xml", str(res, "xml")));
                envio.setEstado(EnvioStatus.RECHAZADO);
                envio.setCodigoSunat(code);
                envio.setDescripcionSunat(truncate(desc));
                envioRepository.save(envio);
                List<Comprobante> boletas = comprobanteRepository.findAllById(comprobanteIds);
                for (Comprobante b : boletas) {
                    b.setCodigoSunat(code);
                    if (anulacion) {
                        b.setEstado(ComprobanteStatus.ANULACION_RECHAZADA);
                        b.setDescripcionSunat(truncate("ANULACIÓN rechazada: " + desc));
                    } else {
                        // Como jyza: siguen pendientes para un nuevo resumen; quedan vinculadas a este
                        // intento solo para poder verlo en su detalle.
                        b.setEnvio(envio);
                        b.setDescripcionSunat(truncate("Resumen rechazado (" + code + "): " + desc));
                    }
                }
                comprobanteRepository.saveAll(boletas);
            });
            return new ResumenResult("RECHAZADO", "SUNAT rechazó el resumen: " + code + " - " + desc, cantidad, prepared.envioId());
        }

        // SUNAT encoló el resumen: se guarda el ticket de inmediato.
        tx.executeWithoutResult(s -> {
            SunatEnvio envio = envioRepository.findById(prepared.envioId()).orElseThrow();
            String nombre = str(res, "nombre");
            envio.setNombre(nombre);
            envio.setXmlPath(files.saveBase64("xml", nombre + ".xml", str(res, "xml")));
            envio.setTicket(str(res, "ticket"));
            envio.setEstado(EnvioStatus.ENVIADO);
            envioRepository.save(envio);
            List<Comprobante> boletas = comprobanteRepository.findAllById(comprobanteIds);
            for (Comprobante b : boletas) {
                if (anulacion) {
                    b.setAnulacionEnvio(envio);
                } else {
                    b.setEstado(ComprobanteStatus.ENVIADO_RESUMEN);
                    b.setEnvio(envio);
                    b.setEnviadoSunatAt(LocalDateTime.now());
                }
            }
            comprobanteRepository.saveAll(boletas);
        });

        // Como jyza: consultar el ticket a los 3 s (y reintentar si se pidió).
        Verdict verdict = esperarVeredicto(prepared.envioId(), intentosConsulta);
        String ticket = str(res, "ticket");
        return switch (verdict) {
            case ACEPTADO -> new ResumenResult("ACEPTADO", "Resumen aceptado por SUNAT.", cantidad, prepared.envioId());
            case RECHAZADO -> new ResumenResult("RECHAZADO", anulacion
                    ? "SUNAT rechazó la anulación. Las boletas siguen vigentes."
                    : "SUNAT rechazó el resumen. Las boletas volvieron a pendientes para reenviarlas.", cantidad,
                    prepared.envioId());
            case PENDIENTE -> new ResumenResult("ENVIADO", "Resumen enviado (ticket " + ticket
                    + "). SUNAT aún no responde: consulta el CDR en unos minutos.", cantidad, prepared.envioId());
        };
    }

    private Verdict esperarVeredicto(Long envioId, int intentos) {
        for (int i = 1; i <= Math.max(1, intentos); i++) {
            sleepSeconds(i == 1 ? 3 : 20);
            try {
                Verdict v = consultarEnvio(envioId);
                if (v != Verdict.PENDIENTE) {
                    return v;
                }
            } catch (RuntimeException e) {
                log.warn("Consulta del ticket del envío {} sin respuesta: {}", envioId, e.getMessage());
            }
        }
        return Verdict.PENDIENTE;
    }

    private static void sleepSeconds(int seconds) {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ── Anulaciones ──────────────────────────────────────────────────────────

    /** Factura aceptada → comunicación de baja (RA). Boleta aceptada → resumen con estado 3. */
    public void solicitarAnulacion(Long id) {
        Comprobante c = tx.execute(s -> {
            Comprobante x = comprobanteRepository.findById(id).orElse(null);
            if (x != null) {
                x.getOrder().getId(); // inicializa la relación fuera de la transacción
            }
            return x;
        });
        if (c == null || c.getEstado() != ComprobanteStatus.ANULACION_PENDIENTE || c.getAnulacionEnvio() != null) {
            return;
        }
        if (!inFlight.add(id)) {
            return;
        }
        try {
            if (c.getTipoDoc() == DocumentType.BOLETA) {
                enviarResumen(c.getFechaEmision(), List.of(id), EnvioType.ANULACION_BOLETAS, "3", 1);
            } else if (c.getTipoDoc() == DocumentType.FACTURA) {
                enviarBaja(id);
            }
        } catch (RuntimeException e) {
            log.error("Error solicitando la anulación de {}", id, e);
        } finally {
            inFlight.remove(id);
        }
    }

    private void enviarBaja(Long id) {
        LocalDate hoy = LocalDate.now(ComprobanteService.LIMA);

        record Prepared(Long envioId, Map<String, Object> request) {}
        Prepared prepared = tx.execute(s -> {
            Comprobante c = comprobanteRepository.findById(id).orElseThrow();
            SunatEnvio nuevo = newEnvio(EnvioType.BAJA, "RA", hoy, c.getFechaEmision());
            nuevo.setSede(c.getSede());
            SunatEnvio envio = envioRepository.saveAndFlush(nuevo);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tipoDoc", c.getTipoDoc().getSunatCode());
            item.put("serie", c.getSerie());
            item.put("correlativo", String.valueOf(c.getCorrelativo()));
            item.put("motivo", "ANULACION DE LA OPERACION");

            Map<String, Object> req = new LinkedHashMap<>();
            req.put("fechaGeneracion", c.getFechaEmision().toString());
            req.put("fechaComunicacion", hoy.toString());
            req.put("correlativo", envio.getCorrelativo());
            req.put("items", List.of(item));
            return new Prepared(envio.getId(), req);
        });

        Map<String, Object> res;
        try {
            res = client.post("/voided", prepared.request());
        } catch (SunatUnavailableException ex) {
            // Se conserva el intento (el correlativo no se reutiliza); la factura sigue en
            // ANULACION_PENDIENTE y se reintenta con un nuevo número.
            tx.executeWithoutResult(s -> envioRepository.findById(prepared.envioId()).ifPresent(e -> {
                e.setEstado(EnvioStatus.RECHAZADO);
                e.setCodigoSunat("SIN_RESPUESTA");
                e.setDescripcionSunat(truncate("No se pudo comunicar con SUNAT: " + ex.getMessage()));
                envioRepository.save(e);
            }));
            log.warn("Baja no enviada, se reintentará: {}", ex.getMessage());
            return;
        }
        if (!bool(res, "success") && SUNAT_OCUPADA.equals(str(res, "code"))) {
            tx.executeWithoutResult(s -> envioRepository.deleteById(prepared.envioId()));
            log.warn("SUNAT ocupada (0135) al enviar la baja; se reintentará.");
            return;
        }

        tx.executeWithoutResult(s -> {
            SunatEnvio envio = envioRepository.findById(prepared.envioId()).orElseThrow();
            Comprobante c = comprobanteRepository.findById(id).orElseThrow();
            String nombre = str(res, "nombre");
            envio.setNombre(nombre);
            envio.setXmlPath(files.saveBase64("xml", nombre + ".xml", str(res, "xml")));
            if (bool(res, "success")) {
                envio.setTicket(str(res, "ticket"));
                envio.setEstado(EnvioStatus.ENVIADO);
                c.setAnulacionEnvio(envio);
            } else {
                envio.setEstado(EnvioStatus.RECHAZADO);
                envio.setCodigoSunat(str(res, "code"));
                envio.setDescripcionSunat(truncate(str(res, "description")));
                c.setEstado(ComprobanteStatus.ANULACION_RECHAZADA);
                c.setCodigoSunat(envio.getCodigoSunat());
                c.setDescripcionSunat(envio.getDescripcionSunat());
            }
            envioRepository.save(envio);
            comprobanteRepository.save(c);
        });
        if (bool(res, "success")) {
            esperarVeredicto(prepared.envioId(), 1);
        }
    }

    // ── Seguimiento de tickets y reintentos ──────────────────────────────────

    /** Consulta a SUNAT los envíos con ticket sin respuesta y actualiza los comprobantes. */
    public void consultarEnvios() {
        List<Long> ids = tx.execute(s -> envioRepository.findByEstado(EnvioStatus.ENVIADO).stream()
                .filter(e -> e.getTicket() != null).map(SunatEnvio::getId).toList());
        if (ids == null) {
            return;
        }
        for (Long envioId : ids) {
            try {
                consultarEnvio(envioId);
            } catch (SunatUnavailableException e) {
                log.warn("No se pudo consultar el envío {}: {}", envioId, e.getMessage());
            } catch (RuntimeException e) {
                log.error("Error consultando el envío {}", envioId, e);
            }
        }
    }

    private Verdict consultarEnvio(Long envioId) {
        String ticket = tx.execute(s -> envioRepository.findById(envioId).orElseThrow().getTicket());
        Map<String, Object> res = client.post("/status", Map.of("ticket", ticket));

        if (!bool(res, "success")) {
            // Sin CDR no hay veredicto (en proceso 98, o SUNAT no respondió): el envío
            // sigue ENVIADO y se vuelve a consultar más tarde. Igual que jyza.
            tx.executeWithoutResult(t -> envioRepository.findById(envioId).ifPresent(e -> {
                e.setDescripcionSunat(truncate("Pendiente de respuesta de SUNAT: " + str(res, "description")));
                envioRepository.save(e);
            }));
            return Verdict.PENDIENTE;
        }

        boolean aceptado = bool(res, "aceptado");
        tx.executeWithoutResult(s -> {
            SunatEnvio envio = envioRepository.findById(envioId).orElseThrow();
            envio.setCodigoSunat(str(res, "code"));
            envio.setDescripcionSunat(truncate(str(res, "description")));
            envio.setEstado(aceptado ? EnvioStatus.ACEPTADO : EnvioStatus.RECHAZADO);
            if (envio.getNombre() != null) {
                envio.setCdrPath(files.saveBase64("cdr", "R-" + envio.getNombre() + ".zip", str(res, "cdr")));
            }
            envioRepository.save(envio);

            if (envio.getTipo() == EnvioType.RESUMEN) {
                List<Comprobante> boletas = comprobanteRepository.findByEnvio(envio);
                for (Comprobante b : boletas) {
                    b.setCodigoSunat(envio.getCodigoSunat());
                    if (aceptado) {
                        b.setEstado(ComprobanteStatus.ACEPTADO);
                        b.setDescripcionSunat(envio.getDescripcionSunat());
                        b.setCdrPath(envio.getCdrPath());
                    } else {
                        // Como jyza: resumen rechazado -> las boletas vuelven a pendientes para reenviarlas.
                        b.setEstado(ComprobanteStatus.PENDIENTE_RESUMEN);
                        b.setDescripcionSunat(truncate("Resumen rechazado: " + envio.getDescripcionSunat()));
                    }
                }
                comprobanteRepository.saveAll(boletas);
            } else {
                // Anulación (boletas) o baja (facturas): si SUNAT la rechaza, siguen vigentes.
                List<Comprobante> anulados = comprobanteRepository.findByAnulacionEnvio(envio);
                for (Comprobante c : anulados) {
                    c.setEstado(aceptado ? ComprobanteStatus.ANULADO : ComprobanteStatus.ANULACION_RECHAZADA);
                    c.setCodigoSunat(envio.getCodigoSunat());
                    c.setDescripcionSunat(truncate("ANULACIÓN: " + envio.getDescripcionSunat()));
                }
                comprobanteRepository.saveAll(anulados);
            }
            log.info("Envío {} ({}) -> {}", envio.getNombre(), envio.getTipo(), envio.getEstado());
        });
        return aceptado ? Verdict.ACEPTADO : Verdict.RECHAZADO;
    }

    /** Reintenta facturas que no pudieron enviarse y anulaciones sin solicitar. */
    public void reintentarPendientes() {
        List<Comprobante> pendientes = tx.execute(s ->
                comprobanteRepository.findByEstadoIn(List.of(
                        ComprobanteStatus.PENDIENTE_SUNAT, ComprobanteStatus.ANULACION_PENDIENTE)));
        if (pendientes == null) {
            return;
        }
        for (Comprobante c : pendientes) {
            if (c.getEstado() == ComprobanteStatus.PENDIENTE_SUNAT && c.getTipoDoc() == DocumentType.FACTURA) {
                emitirFactura(c.getId());
            } else if (c.getEstado() == ComprobanteStatus.ANULACION_PENDIENTE && c.getAnulacionEnvio() == null) {
                solicitarAnulacion(c.getId());
            }
        }
    }

    // ── Utilidades ───────────────────────────────────────────────────────────

    private SunatEnvio newEnvio(EnvioType tipo, String grupo, LocalDate fechaEnvio, LocalDate fechaGeneracion) {
        int correlativo = envioRepository.maxCorrelativo(grupo, fechaEnvio) + 1;
        return SunatEnvio.builder()
                .tipo(tipo)
                .grupo(grupo)
                .fechaEnvio(fechaEnvio)
                .fechaGeneracion(fechaGeneracion)
                .correlativo(correlativo)
                .estado(EnvioStatus.ENVIADO)
                .build();
    }

    private static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? null : String.valueOf(v);
    }

    private static boolean bool(Map<String, Object> m, String key) {
        return Boolean.TRUE.equals(m.get(key));
    }

    private static String truncate(String s) {
        return s != null && s.length() > 990 ? s.substring(0, 990) : s;
    }
}
