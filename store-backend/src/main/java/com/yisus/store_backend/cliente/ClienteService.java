package com.yisus.store_backend.cliente;

import com.yisus.store_backend.cliente.dto.ClienteDTO;
import com.yisus.store_backend.cliente.dto.ClienteHistorialDTO;
import com.yisus.store_backend.cliente.dto.ClienteRequest;
import com.yisus.store_backend.cliente.model.Cliente;
import com.yisus.store_backend.cliente.repository.ClienteRepository;
import com.yisus.store_backend.common.exception.DuplicateResourceException;
import com.yisus.store_backend.common.exception.ResourceNotFoundException;
import com.yisus.store_backend.order.model.Order;
import com.yisus.store_backend.order.model.OrderItem;
import com.yisus.store_backend.sede.context.SedeContext;
import com.yisus.store_backend.sede.model.Sede;
import com.yisus.store_backend.sunat.model.Comprobante;
import com.yisus.store_backend.sunat.model.ComprobanteStatus;
import com.yisus.store_backend.sunat.repository.ComprobanteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Clientes registrados por sede. Se crean solos al vender con documento (DNI, carnet de
 * extranjería, pasaporte o RUC) o a mano desde el panel, y se les añaden datos de contacto.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ClienteService {

    /** Nombre provisional cuando se vende con documento pero sin nombre (boleta menor a S/ 700). */
    public static final String SIN_NOMBRE = "(Sin nombre)";

    private final ClienteRepository clienteRepository;
    private final ComprobanteRepository comprobanteRepository;
    private final SedeContext sedeContext;

    // ── Alta automática al vender ────────────────────────────────────────────

    /** Registra al cliente de una venta si aún no existe en la sede (o completa su nombre si faltaba). */
    @Transactional
    public void registrarDesdeVenta(Sede sede, String docType, String numero, String nombre) {
        if (sede == null || !DocumentoIdentidad.identifica(docType, numero)) {
            return;
        }
        String nombreReal = esNombreReal(nombre) ? nombre.trim() : null;
        Optional<Cliente> existente = clienteRepository.findFirstBySede_IdAndDocTypeAndNumero(sede.getId(), docType, numero);
        if (existente.isPresent()) {
            Cliente c = existente.get();
            if (nombreReal != null && SIN_NOMBRE.equals(c.getNombre())) {
                c.setNombre(nombreReal);
                clienteRepository.save(c);
            }
            return;
        }
        clienteRepository.save(Cliente.builder()
                .sede(sede)
                .docType(docType)
                .numero(numero)
                .nombre(nombreReal != null ? nombreReal : SIN_NOMBRE)
                .build());
        log.info("Cliente registrado al vender: {} {} ({})", docType, numero, sede.getNombre());
    }

    /** Cliente registrado en la sede actual (para el buscador de la venta). */
    @Transactional(readOnly = true)
    public Optional<Cliente> buscarRegistrado(String docType, String numero) {
        return clienteRepository.findFirstByDocTypeAndNumeroOrderByUpdatedAtDesc(docType, DocumentoIdentidad.normalizar(numero));
    }

    // ── Panel ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ClienteDTO> listar(String search, int limit) {
        String q = search == null || search.isBlank() ? "%" : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        List<Cliente> clientes = clienteRepository.buscar(q, PageRequest.of(0, Math.max(1, Math.min(limit, 500))));
        Map<String, Object[]> stats = statsPorCliente(clientes);
        return clientes.stream().map(c -> toDTO(c, stats.get(key(c.getSede().getId(), c.getDocType(), c.getNumero())))).toList();
    }

    @Transactional(readOnly = true)
    public ClienteDTO get(Long id) {
        Cliente c = find(id);
        return toDTO(c, statsPorCliente(List.of(c)).get(key(c.getSede().getId(), c.getDocType(), c.getNumero())));
    }

    @Transactional
    public ClienteDTO crear(ClienteRequest r) {
        Sede sede = sedeContext.requireSede();
        String docType = r.getDocType() == null ? "" : r.getDocType().trim();
        String numero = DocumentoIdentidad.normalizar(r.getNumero());
        DocumentoIdentidad.validar(docType, numero);
        if ("1".equals(docType) && "00000000".equals(numero)) {
            throw new IllegalArgumentException("Ese DNI es el genérico de \"clientes varios\".");
        }
        if (clienteRepository.findFirstBySede_IdAndDocTypeAndNumero(sede.getId(), docType, numero).isPresent()) {
            throw new DuplicateResourceException("Ya existe un cliente con ese documento en esta sede.");
        }
        Cliente c = Cliente.builder().sede(sede).docType(docType).numero(numero).build();
        aplicarDatos(c, r);
        return get(clienteRepository.save(c).getId());
    }

    /** Edita los datos de contacto y el nombre (el documento no cambia). */
    @Transactional
    public ClienteDTO actualizar(Long id, ClienteRequest r) {
        Cliente c = find(id);
        aplicarDatos(c, r);
        clienteRepository.save(c);
        return get(id);
    }

    @Transactional(readOnly = true)
    public ClienteHistorialDTO historial(Long id) {
        Cliente cliente = find(id);
        List<Comprobante> comprobantes = comprobanteRepository
                .findBySede_IdAndClienteTipoDocAndClienteNumeroOrderByCreatedAtDesc(
                        cliente.getSede().getId(), cliente.getDocType(), cliente.getNumero());

        List<ClienteHistorialDTO.Compra> compras = new ArrayList<>();
        Map<String, ClienteHistorialDTO.ProductoComprado> productos = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        long vigentes = 0;

        for (Comprobante c : comprobantes) {
            boolean anulado = esAnulado(c.getEstado());
            Order order = c.getOrder();
            List<ClienteHistorialDTO.Item> items = new ArrayList<>();
            for (OrderItem it : order.getOrderItems()) {
                BigDecimal lineTotal = it.getUnitPrice().multiply(BigDecimal.valueOf(it.getQuantity()));
                String nombre = it.getProduct() != null ? it.getProduct().getName() : "—";
                items.add(ClienteHistorialDTO.Item.builder()
                        .producto(nombre).cantidad(it.getQuantity())
                        .precioUnitario(it.getUnitPrice()).total(lineTotal)
                        .build());
                if (!anulado) {
                    Long productId = it.getProduct() != null ? it.getProduct().getId() : null;
                    ClienteHistorialDTO.ProductoComprado p = productos.computeIfAbsent(productId + "|" + nombre,
                            k -> ClienteHistorialDTO.ProductoComprado.builder()
                                    .productId(productId).producto(nombre)
                                    .cantidad(0).total(BigDecimal.ZERO).veces(0).build());
                    p.setCantidad(p.getCantidad() + it.getQuantity());
                    p.setTotal(p.getTotal().add(lineTotal));
                    p.setVeces(p.getVeces() + 1);
                    if (p.getUltimaCompra() == null || c.getCreatedAt().isAfter(p.getUltimaCompra())) {
                        p.setUltimaCompra(c.getCreatedAt());
                    }
                }
            }
            if (!anulado) {
                vigentes++;
                total = total.add(c.getTotal());
            }
            compras.add(ClienteHistorialDTO.Compra.builder()
                    .comprobanteId(c.getId())
                    .orderId(order.getId())
                    .tipoDoc(c.getTipoDoc())
                    .numero(c.getNumero())
                    .estado(c.getEstado())
                    .fecha(c.getCreatedAt())
                    .total(c.getTotal())
                    .sedeNombre(c.getSede() != null ? c.getSede().getNombre() : null)
                    .vendedor(order.getUser() != null ? order.getUser().getName() : null)
                    .items(items)
                    .build());
        }

        List<ClienteHistorialDTO.ProductoComprado> masComprados = new ArrayList<>(productos.values());
        masComprados.sort(Comparator.comparingLong(ClienteHistorialDTO.ProductoComprado::getCantidad).reversed());

        return ClienteHistorialDTO.builder()
                .cliente(get(id))
                .ticketPromedio(vigentes > 0 ? total.divide(BigDecimal.valueOf(vigentes), 2, RoundingMode.HALF_UP) : BigDecimal.ZERO)
                .compras(compras)
                .productos(masComprados)
                .build();
    }

    // ── Internos ─────────────────────────────────────────────────────────────

    private Cliente find(Long id) {
        // El filtro de sede impide abrir clientes de otra sede.
        return clienteRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado"));
    }

    private static void aplicarDatos(Cliente c, ClienteRequest r) {
        c.setNombre(r.getNombre().trim());
        c.setEmail(blankToNull(r.getEmail()));
        c.setTelefono(blankToNull(r.getTelefono()));
        c.setTelefono2(blankToNull(r.getTelefono2()));
        c.setDireccion(blankToNull(r.getDireccion()));
        c.setNotas(blankToNull(r.getNotas()));
    }

    /** sedeId|tipo|número -> [sedeId, tipo, número, vigentes, anulados, total, última]. */
    private Map<String, Object[]> statsPorCliente(List<Cliente> clientes) {
        if (clientes.isEmpty()) return Map.of();
        Set<String> numeros = new HashSet<>();
        clientes.forEach(c -> numeros.add(c.getNumero()));
        Map<String, Object[]> map = new HashMap<>();
        for (Object[] r : comprobanteRepository.statsClientes(numeros)) {
            map.put(key(((Number) r[0]).longValue(), (String) r[1], (String) r[2]), r);
        }
        return map;
    }

    private static String key(Long sedeId, String docType, String numero) {
        return sedeId + "|" + docType + "|" + numero;
    }

    private static ClienteDTO toDTO(Cliente c, Object[] stats) {
        return ClienteDTO.builder()
                .id(c.getId())
                .sedeId(c.getSede().getId())
                .sedeNombre(c.getSede().getNombre())
                .docType(c.getDocType())
                .numero(c.getNumero())
                .nombre(c.getNombre())
                .email(c.getEmail())
                .telefono(c.getTelefono())
                .telefono2(c.getTelefono2())
                .direccion(c.getDireccion())
                .notas(c.getNotas())
                .compras(stats != null ? ((Number) stats[3]).longValue() : 0)
                .anulados(stats != null ? ((Number) stats[4]).longValue() : 0)
                .total(stats != null && stats[5] != null ? (BigDecimal) stats[5] : BigDecimal.ZERO)
                .ultimaCompra(stats != null ? (LocalDateTime) stats[6] : null)
                .createdAt(c.getCreatedAt())
                .build();
    }

    private static boolean esAnulado(ComprobanteStatus e) {
        return e == ComprobanteStatus.ANULADO || e == ComprobanteStatus.ANULACION_PENDIENTE;
    }

    private static boolean esNombreReal(String n) {
        return n != null && !n.isBlank() && !n.trim().equalsIgnoreCase("CLIENTES VARIOS")
                && !n.trim().equalsIgnoreCase("Público General");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
