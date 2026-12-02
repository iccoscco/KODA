package com.yisus.store_backend.sunat.service;

import com.yisus.store_backend.order.model.Order;
import com.yisus.store_backend.order.model.OrderItem;
import com.yisus.store_backend.sunat.config.SunatProperties;
import com.yisus.store_backend.sunat.dto.ClientDocumentDTO;
import com.yisus.store_backend.sunat.dto.ComprobanteDTO;
import com.yisus.store_backend.sunat.model.*;
import com.yisus.store_backend.sunat.repository.ComprobanteRepository;
import com.yisus.store_backend.sunat.repository.ComprobanteSerieRepository;
import com.yisus.store_backend.sunat.repository.SunatEnvioRepository;
import com.yisus.store_backend.sunat.dto.PendingDayDTO;
import com.yisus.store_backend.sunat.dto.SunatEnvioDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Crea y numera los comprobantes de cada venta. Se ejecuta dentro de la misma
 * transacción de la venta: si algo falla, no se guarda ni la venta ni el comprobante.
 * El envío a SUNAT ocurre después (ver {@link SunatEmissionService}).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ComprobanteService {

    public static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final BigDecimal IGV_FACTOR = new BigDecimal("1.18");
    /** Desde este monto SUNAT exige identificar al comprador en la boleta. */
    private static final BigDecimal BOLETA_DNI_OBLIGATORIO = new BigDecimal("700.00");

    private final ComprobanteRepository comprobanteRepository;
    private final ComprobanteSerieRepository serieRepository;
    private final SunatEnvioRepository envioRepository;
    private final SunatProperties props;
    private final ApplicationEventPublisher events;
    private final com.yisus.store_backend.cliente.ClienteService clienteService;

    /** Línea de comprobante con IGV desglosado (precio de venta ya incluye IGV 18%). */
    public record Line(String codigo, String descripcion, BigDecimal cantidad, BigDecimal valorUnitario,
                       BigDecimal base, BigDecimal igv, BigDecimal total) {}

    public record FacturaCreatedEvent(Long comprobanteId) {}

    public record AnulacionRequestedEvent(Long comprobanteId) {}

    // ── Creación ─────────────────────────────────────────────────────────────

    @Transactional
    public Comprobante createFor(Order order, DocumentType tipo, ClientDocumentDTO client) {
        DocumentType type = tipo != null ? tipo : DocumentType.RECIBO;
        if (type != DocumentType.RECIBO && !props.isEnabled()) {
            throw new IllegalArgumentException("La facturación electrónica está deshabilitada; solo se permiten recibos.");
        }

        List<Line> lines = computeLines(order);
        BigDecimal base = lines.stream().map(Line::base).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal igv = lines.stream().map(Line::igv).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = lines.stream().map(Line::total).reduce(BigDecimal.ZERO, BigDecimal::add);

        ClientDocumentDTO c = normalizeClient(type, client, total);
        com.yisus.store_backend.sede.model.Sede sede = order.getSede();
        // Series del punto de emisión: la caja donde se registró la venta.
        com.yisus.store_backend.cash.model.CashRegister caja = order.getCashRegister();
        String serie = switch (type) {
            case RECIBO -> caja != null && caja.getSerieRecibo() != null ? caja.getSerieRecibo() : props.getSerieRecibo();
            case BOLETA -> caja != null && caja.getSerieBoleta() != null ? caja.getSerieBoleta() : props.getSerieBoleta();
            case FACTURA -> caja != null && caja.getSerieFactura() != null ? caja.getSerieFactura() : props.getSerieFactura();
        };

        Comprobante comprobante = Comprobante.builder()
                .sede(sede)
                .order(order)
                .tipoDoc(type)
                .serie(serie)
                .correlativo(nextNumber(type, serie))
                .estado(switch (type) {
                    case RECIBO -> ComprobanteStatus.RECIBO_INTERNO;
                    case BOLETA -> ComprobanteStatus.PENDIENTE_RESUMEN;
                    case FACTURA -> ComprobanteStatus.PENDIENTE_SUNAT;
                })
                .clienteTipoDoc(c.getDocType())
                .clienteNumero(c.getDocNumber())
                .clienteNombre(c.getName())
                .fechaEmision(LocalDate.now(LIMA))
                .subtotal(base)
                .igv(igv)
                .total(total)
                .build();
        Comprobante saved = comprobanteRepository.save(comprobante);

        // Cliente identificado con documento: queda registrado en la sede (si aún no existía).
        clienteService.registrarDesdeVenta(sede, c.getDocType(), c.getDocNumber(), c.getName());

        if (type == DocumentType.FACTURA) {
            events.publishEvent(new FacturaCreatedEvent(saved.getId()));
        }
        log.info("Comprobante {} {} creado para la orden {}", type, saved.getNumero(), order.getId());
        return saved;
    }

    private ClientDocumentDTO normalizeClient(DocumentType type, ClientDocumentDTO in, BigDecimal total) {
        String docType = in != null && in.getDocType() != null ? in.getDocType().trim() : "";
        String number = in != null && in.getDocNumber() != null ? in.getDocNumber().trim() : "";
        String name = in != null && in.getName() != null ? in.getName().trim() : "";

        switch (type) {
            case FACTURA -> {
                if (!"6".equals(docType) || !number.matches("\\d{11}")) {
                    throw new IllegalArgumentException("La factura requiere un cliente con RUC de 11 dígitos.");
                }
                if (name.isEmpty()) {
                    throw new IllegalArgumentException("La factura requiere la razón social del cliente.");
                }
            }
            case BOLETA -> {
                number = number.toUpperCase(java.util.Locale.ROOT);
                boolean hasDoc = !docType.isEmpty() && !"0".equals(docType) && !number.isEmpty();
                boolean identificacionObligatoria = total.compareTo(BOLETA_DNI_OBLIGATORIO) >= 0;
                if (hasDoc) {
                    validarDocumentoBoleta(docType, number);
                } else {
                    if (identificacionObligatoria) {
                        throw new IllegalArgumentException(
                                "Las boletas desde S/ 700.00 requieren el documento del cliente (DNI, carnet de extranjería o pasaporte).");
                    }
                    docType = "1";
                    number = "00000000";
                }
                if (name.isEmpty() || name.equalsIgnoreCase("Público General") || name.equalsIgnoreCase("CLIENTES VARIOS")) {
                    name = "";
                }
                if (name.isEmpty()) {
                    if (identificacionObligatoria) {
                        throw new IllegalArgumentException("Las boletas desde S/ 700.00 requieren el nombre del cliente.");
                    }
                    name = "CLIENTES VARIOS";
                }
            }
            case RECIBO -> {
                // Documento opcional: si se indica, el recibo queda en el historial del cliente.
                number = number.toUpperCase(java.util.Locale.ROOT);
                if (!number.isEmpty() && !docType.isEmpty() && !"0".equals(docType)) {
                    validarDocumentoBoleta(docType, number);
                } else {
                    docType = "0";
                    number = "-";
                }
                if (name.isEmpty() || name.equalsIgnoreCase("Público General")) name = "CLIENTES VARIOS";
            }
        }
        return ClientDocumentDTO.builder().docType(docType).docNumber(number).name(name).build();
    }

    private static void validarDocumentoBoleta(String docType, String number) {
        com.yisus.store_backend.cliente.DocumentoIdentidad.validar(docType, number);
    }

    /** Siguiente correlativo, con bloqueo para que dos ventas simultáneas no repitan número. */
    private int nextNumber(DocumentType type, String serie) {
        ComprobanteSerie row = serieRepository.findForUpdate(type, serie).orElseGet(() -> {
            try {
                return serieRepository.saveAndFlush(ComprobanteSerie.builder()
                        .tipoDoc(type).serie(serie).ultimoNumero(Math.max(0, props.getStartNumber() - 1)).build());
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                return serieRepository.findForUpdate(type, serie).orElseThrow();
            }
        });
        int next = row.getUltimoNumero() + 1;
        row.setUltimoNumero(next);
        serieRepository.save(row);
        return next;
    }

    // ── Cálculo de importes ──────────────────────────────────────────────────

    /** El precio de venta cobrado incluye IGV: base = total / 1.18. */
    public static List<Line> computeLines(Order order) {
        List<Line> lines = new ArrayList<>();
        for (OrderItem item : order.getOrderItems()) {
            BigDecimal qty = BigDecimal.valueOf(item.getQuantity());
            BigDecimal total = item.getUnitPrice().multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal base = total.divide(IGV_FACTOR, 2, RoundingMode.HALF_UP);
            BigDecimal igv = total.subtract(base);
            BigDecimal valorUnitario = qty.signum() == 0 ? BigDecimal.ZERO
                    : base.divide(qty, 6, RoundingMode.HALF_UP);
            String sku = item.getProduct().getSku();
            String codigo = (sku != null && !sku.isBlank() && !sku.startsWith("DEL_"))
                    ? sku : "P" + item.getProduct().getId();
            lines.add(new Line(codigo, item.getProduct().getName(), qty, valorUnitario, base, igv, total));
        }
        return lines;
    }

    // ── Anulación ────────────────────────────────────────────────────────────

    /**
     * Llamado al cancelar una venta. Lo que nunca llegó a SUNAT se anula localmente;
     * lo ya informado/aceptado se da de baja en SUNAT (asíncrono, tras confirmar la transacción).
     */
    @Transactional
    public void onOrderCancelled(Order order) {
        Optional<Comprobante> opt = comprobanteRepository.findByOrderId(order.getId());
        if (opt.isEmpty()) {
            return;
        }
        Comprobante c = opt.get();
        switch (c.getEstado()) {
            case RECIBO_INTERNO, PENDIENTE_SUNAT, PENDIENTE_RESUMEN, RECHAZADO -> {
                c.setEstado(ComprobanteStatus.ANULADO);
                c.setDescripcionSunat("Anulado antes de ser informado a SUNAT.");
                comprobanteRepository.save(c);
            }
            case ACEPTADO -> {
                c.setEstado(ComprobanteStatus.ANULACION_PENDIENTE);
                comprobanteRepository.save(c);
                events.publishEvent(new AnulacionRequestedEvent(c.getId()));
            }
            case ENVIADO_RESUMEN -> throw new IllegalStateException(
                    "La boleta " + c.getNumero() + " se está informando a SUNAT; intenta anular en unos minutos.");
            default -> { /* ya anulado o en proceso de anulación */ }
        }
    }

    // ── Consultas ────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Optional<ComprobanteDTO> findByOrderId(Long orderId) {
        return comprobanteRepository.findByOrderId(orderId).map(this::toDTO);
    }

    @Transactional(readOnly = true)
    public Map<Long, ComprobanteDTO> findByOrderIds(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        return comprobanteRepository.findByOrderIdIn(orderIds).stream()
                .collect(Collectors.toMap(c -> c.getOrder().getId(), this::toDTO));
    }

    /** Últimos comprobantes (más recientes primero), con filtros opcionales. */
    @Transactional(readOnly = true)
    public List<ComprobanteDTO> list(DocumentType tipo, ComprobanteStatus estado, int limit) {
        return comprobanteRepository.findTop500ByOrderByCreatedAtDesc().stream()
                .filter(c -> tipo == null || c.getTipoDoc() == tipo)
                .filter(c -> estado == null || c.getEstado() == estado)
                .limit(Math.max(1, limit))
                .map(this::toDTO)
                .toList();
    }

    /** Cantidad de comprobantes que requieren una acción o esperan a SUNAT. */
    @Transactional(readOnly = true)
    public Map<String, Long> pendingCounts() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("boletasPendientes", comprobanteRepository.countByTipoDocAndEstado(DocumentType.BOLETA, ComprobanteStatus.PENDIENTE_RESUMEN));
        m.put("facturasPendientes", comprobanteRepository.countByTipoDocAndEstado(DocumentType.FACTURA, ComprobanteStatus.PENDIENTE_SUNAT));
        m.put("rechazados", comprobanteRepository.countByEstado(ComprobanteStatus.RECHAZADO));
        m.put("esperandoSunat", comprobanteRepository.countByEstado(ComprobanteStatus.ENVIADO_RESUMEN)
                + comprobanteRepository.countByEstado(ComprobanteStatus.ANULACION_PENDIENTE));
        return m;
    }

    // ── Resúmenes diarios (como jyza: DailySummaries index/view y previsualizar) ──

    @Transactional(readOnly = true)
    public List<SunatEnvioDTO> listEnvios() {
        return envioRepository.findTop300ByOrderByCreatedAtDesc().stream()
                .map(e -> toEnvioDTO(e, comprobanteRepository.countByAnyEnvio(e)))
                .toList();
    }

    @Transactional(readOnly = true)
    public SunatEnvioDTO getEnvio(Long id) {
        SunatEnvio e = envioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Resumen no encontrado"));
        Map<Long, Comprobante> incluidos = new LinkedHashMap<>();
        comprobanteRepository.findByEnvio(e).forEach(c -> incluidos.put(c.getId(), c));
        comprobanteRepository.findByAnulacionEnvio(e).forEach(c -> incluidos.put(c.getId(), c));
        List<ComprobanteDTO> comprobantes = incluidos.values().stream()
                .sorted(Comparator.comparing(Comprobante::getSerie).thenComparing(Comprobante::getCorrelativo))
                .map(this::toDTO)
                .toList();
        SunatEnvioDTO dto = toEnvioDTO(e, comprobantes.size());
        dto.setComprobantes(comprobantes);
        dto.setTotal(comprobantes.stream().map(ComprobanteDTO::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        return dto;
    }

    /**
     * Boletas pendientes de resumen agrupadas por sede y fecha de emisión (más antigua primero).
     * En cada sede solo se puede enviar su fecha más antigua.
     */
    @Transactional(readOnly = true)
    public List<PendingDayDTO> pendientesPorFecha() {
        List<Comprobante> pendientes = comprobanteRepository
                .findByTipoDocAndEstadoOrderByFechaEmisionAscCorrelativoAsc(DocumentType.BOLETA, ComprobanteStatus.PENDIENTE_RESUMEN);
        // sede -> fecha -> boletas (sedes por nombre, fechas ascendentes)
        Map<String, TreeMap<LocalDate, List<Comprobante>>> porSede = new TreeMap<>();
        for (Comprobante c : pendientes) {
            String key = (c.getSede() != null ? c.getSede().getNombre() : "") + "#" + (c.getSede() != null ? c.getSede().getId() : 0);
            porSede.computeIfAbsent(key, k -> new TreeMap<>())
                    .computeIfAbsent(c.getFechaEmision(), k -> new ArrayList<>()).add(c);
        }
        List<PendingDayDTO> dias = new ArrayList<>();
        for (TreeMap<LocalDate, List<Comprobante>> fechas : porSede.values()) {
            boolean primera = true;
            for (Map.Entry<LocalDate, List<Comprobante>> e : fechas.entrySet()) {
                List<Comprobante> boletas = e.getValue();
                com.yisus.store_backend.sede.model.Sede sede = boletas.get(0).getSede();
                dias.add(PendingDayDTO.builder()
                        .sedeId(sede != null ? sede.getId() : null)
                        .sedeNombre(sede != null ? sede.getNombre() : null)
                        .fecha(e.getKey())
                        .cantidad(boletas.size())
                        .total(boletas.stream().map(Comprobante::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add))
                        .puedeEnviar(primera)
                        .enEsteEnvio(Math.min(boletas.size(), 100))
                        .boletas(boletas.stream().map(this::toDTO).toList())
                        .build());
                primera = false;
            }
        }
        return dias;
    }

    private SunatEnvioDTO toEnvioDTO(SunatEnvio e, long cantidad) {
        return SunatEnvioDTO.builder()
                .id(e.getId())
                .tipo(e.getTipo())
                .sedeId(e.getSede() != null ? e.getSede().getId() : null)
                .sedeNombre(e.getSede() != null ? e.getSede().getNombre() : null)
                .nombre(e.getNombre())
                .fechaGeneracion(e.getFechaGeneracion())
                .fechaEnvio(e.getFechaEnvio())
                .correlativo(e.getCorrelativo())
                .ticket(e.getTicket())
                .estado(e.getEstado())
                .codigoSunat(e.getCodigoSunat())
                .descripcionSunat(e.getDescripcionSunat())
                .tieneXml(e.getXmlPath() != null)
                .tieneCdr(e.getCdrPath() != null)
                .cantidad(cantidad)
                .createdAt(e.getCreatedAt())
                .build();
    }

    public ComprobanteDTO toDTO(Comprobante c) {
        return ComprobanteDTO.builder()
                .id(c.getId())
                .orderId(c.getOrder().getId())
                .sedeId(c.getSede() != null ? c.getSede().getId() : null)
                .sedeNombre(c.getSede() != null ? c.getSede().getNombre() : null)
                .tipoDoc(c.getTipoDoc())
                .serie(c.getSerie())
                .correlativo(c.getCorrelativo())
                .numero(c.getNumero())
                .estado(c.getEstado())
                .clienteTipoDoc(c.getClienteTipoDoc())
                .clienteNumero(c.getClienteNumero())
                .clienteNombre(c.getClienteNombre())
                .fechaEmision(c.getFechaEmision())
                .subtotal(c.getSubtotal())
                .igv(c.getIgv())
                .total(c.getTotal())
                .codigoSunat(c.getCodigoSunat())
                .descripcionSunat(c.getDescripcionSunat())
                .hashXml(c.getHashXml())
                .tieneXml(c.getXmlPath() != null)
                .tieneCdr(c.getCdrPath() != null)
                .enviadoSunatAt(c.getEnviadoSunatAt())
                .createdAt(c.getCreatedAt())
                .build();
    }
}
