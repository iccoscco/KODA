package com.yisus.store_backend.sync.cloud;

import com.yisus.store_backend.cash.model.CashRegister;
import com.yisus.store_backend.cash.repository.CashRegisterRepository;
import com.yisus.store_backend.sede.context.SedeContext;
import com.yisus.store_backend.sync.RowCodec;
import com.yisus.store_backend.sync.SyncProtocol.CashRegisterOption;
import com.yisus.store_backend.sync.SyncProtocol.Event;
import com.yisus.store_backend.sync.SyncProtocol.PullResponse;
import com.yisus.store_backend.sync.SyncProtocol.PushResponse;
import com.yisus.store_backend.sync.SyncProtocol.RegisterRequest;
import com.yisus.store_backend.sync.SyncProtocol.RegisterResponse;
import com.yisus.store_backend.sync.SyncTables;
import com.yisus.store_backend.user.model.User;
import com.yisus.store_backend.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Lado nube de la sincronización: vincula cajas instaladas, aplica lo que envían
 * (ventas, caja, stock, comprobantes) y les entrega la foto de catálogo/usuarios/config.
 *
 * <p>Aplicar es idempotente: cada evento trae el estado actual de la fila y se guarda con
 * INSERT ... ON CONFLICT. Los efectos secundarios (stock, total vendido) solo se aplican
 * cuando la fila es nueva o cambia de estado, así que reenviar un evento no duplica nada.
 */
@Service
@Profile("!edge")
@Slf4j
public class CloudSyncService {

    private static final Set<String> CANCELABLE_LOCALLY =
            Set.of("RECIBO_INTERNO", "PENDIENTE_SUNAT", "PENDIENTE_RESUMEN", "RECHAZADO");

    private final JdbcTemplate jdbc;
    private final RowCodec codec;
    private final TransactionTemplate tx;
    private final SyncNodeRepository nodes;
    private final CashRegisterRepository cashRegisters;
    private final UserRepository users;
    private final AuthenticationManager authManager;
    private final SecureRandom random = new SecureRandom();

    public CloudSyncService(JdbcTemplate jdbc,
                            PlatformTransactionManager txManager,
                            SyncNodeRepository nodes,
                            CashRegisterRepository cashRegisters,
                            UserRepository users,
                            AuthenticationManager authManager) {
        this.jdbc = jdbc;
        this.codec = new RowCodec(jdbc, false);
        this.tx = new TransactionTemplate(txManager);
        this.nodes = nodes;
        this.cashRegisters = cashRegisters;
        this.users = users;
        this.authManager = authManager;
    }

    // ── Vinculación ──────────────────────────────────────────────────────────

    /** Cajas que el administrador puede vincular. */
    public List<CashRegisterOption> cashRegistersFor(String email, String password) {
        User admin = authenticateAdmin(email, password);
        return tx.execute(s -> {
            List<CashRegister> all = cashRegisters.findAllByOrderByIdAsc();
            return all.stream()
                    .filter(cr -> cr.getSede() != null)
                    .filter(cr -> SedeContext.isSuperAdmin(admin)
                            || (admin.getSede() != null && admin.getSede().getId().equals(cr.getSede().getId())))
                    .map(cr -> new CashRegisterOption(cr.getId(), cr.getName(), cr.getSede().getId(),
                            cr.getSede().getNombre(), nodes.existsByCashRegisterIdAndIsActiveTrue(cr.getId())))
                    .toList();
        });
    }

    public RegisterResponse register(RegisterRequest req) {
        User admin = authenticateAdmin(req.email(), req.password());
        String token = newToken();
        SyncNode node = tx.execute(s -> {
            CashRegister cr = cashRegisters.findById(req.cashRegisterId())
                    .orElseThrow(() -> new IllegalArgumentException("La caja no existe."));
            if (cr.getSede() == null) {
                throw new IllegalArgumentException("La caja no tiene sede asignada.");
            }
            if (!SedeContext.isSuperAdmin(admin)
                    && (admin.getSede() == null || !admin.getSede().getId().equals(cr.getSede().getId()))) {
                throw new IllegalArgumentException("No puedes vincular una caja de otra sede.");
            }
            if (cr.getSerieBoleta() == null || cr.getSerieFactura() == null || cr.getSerieRecibo() == null) {
                throw new IllegalArgumentException("La caja no tiene sus series SUNAT asignadas.");
            }
            List<SyncNode> active = nodes.findByCashRegisterIdAndIsActiveTrue(cr.getId());
            if (!active.isEmpty() && !req.replace()) {
                throw new IllegalStateException("La caja \"" + cr.getName()
                        + "\" ya está vinculada a otro equipo. Confirma el reemplazo para moverla a este.");
            }
            active.forEach(n -> n.setIsActive(false));
            nodes.saveAll(active);
            List<Long> open = jdbc.queryForList(
                    "SELECT id FROM cash_openings WHERE cash_register_id = ? AND is_active = true", Long.class, cr.getId());
            for (Long sessionId : open) {
                if (sessionId < SyncTables.ID_RANGE) {
                    // Abierta desde la web: que la cierren ahí (con su arqueo).
                    throw new IllegalStateException("Cierra la caja \"" + cr.getName()
                            + "\" en el sistema web antes de vincularla a este equipo.");
                }
                // Abierta por un equipo anterior (reemplazado o dañado): no se puede cerrar desde él.
                // Se cierra sin arqueo para que el nuevo equipo pueda abrir su propia sesión.
                jdbc.update("UPDATE cash_openings SET is_active = false, closed_at = ? WHERE id = ?",
                        java.sql.Timestamp.valueOf(LocalDateTime.now()), sessionId);
                log.warn("Sesión de caja {} del equipo anterior cerrada sin arqueo al vincular la caja {}",
                        sessionId, cr.getId());
            }
            return nodes.save(SyncNode.builder()
                    .sedeId(cr.getSede().getId())
                    .cashRegisterId(cr.getId())
                    .deviceName(req.deviceName())
                    .tokenHash(sha256(token))
                    .isActive(true)
                    .registeredBy(admin.getEmail())
                    .eventsApplied(0L)
                    .build());
        });
        log.info("Caja instalada vinculada: nodo {} -> caja {} (sede {}) por {}",
                node.getId(), node.getCashRegisterId(), node.getSedeId(), admin.getEmail());
        return new RegisterResponse(node.getId(), token, node.getSedeId(), node.getCashRegisterId(),
                SyncTables.idBase(node.getId()));
    }

    private User authenticateAdmin(String email, String password) {
        try {
            authManager.authenticate(new UsernamePasswordAuthenticationToken(email, password));
        } catch (AuthenticationException e) {
            throw new IllegalArgumentException("Correo o contraseña incorrectos.");
        }
        return tx.execute(s -> {
            User u = users.findByEmail(email).orElseThrow();
            boolean allowed = SedeContext.isSuperAdmin(u)
                    || (u.getRole() != null && u.getRole().getPermissions().stream()
                        .anyMatch(p -> "settings.update".equals(p.getName())));
            if (!allowed) {
                throw new IllegalArgumentException("Se necesita un administrador (permiso settings.update) para vincular la caja.");
            }
            if (u.getSede() != null) u.getSede().getId();
            return u;
        });
    }

    /** Nodo activo con ese token, o excepción. */
    public SyncNode authenticateNode(Long nodeId, String token) {
        if (nodeId == null || token == null) {
            throw new SecurityException("Caja no identificada.");
        }
        SyncNode node = nodes.findById(nodeId).orElseThrow(() -> new SecurityException("Caja no registrada."));
        if (!Boolean.TRUE.equals(node.getIsActive())) {
            throw new SecurityException("Esta caja fue desvinculada (otro equipo la reemplazó).");
        }
        if (!MessageDigest.isEqual(sha256(token).getBytes(StandardCharsets.US_ASCII),
                node.getTokenHash().getBytes(StandardCharsets.US_ASCII))) {
            throw new SecurityException("Token de caja inválido.");
        }
        return node;
    }

    // ── Push: la caja envía sus cambios ──────────────────────────────────────

    public PushResponse applyEvents(SyncNode node, List<Event> events) {
        int applied = 0;
        String error = null;
        for (Event e : events) {
            try {
                tx.executeWithoutResult(s -> applyEvent(node, e));
                applied++;
            } catch (RuntimeException ex) {
                error = e.table() + "#" + e.id() + ": " + ex.getMessage();
                log.warn("Sync nodo {}: evento rechazado {}", node.getId(), error);
                break;
            }
        }
        final int count = applied;
        tx.executeWithoutResult(s -> {
            SyncNode n = nodes.findById(node.getId()).orElseThrow();
            n.setLastSeenAt(LocalDateTime.now());
            n.setEventsApplied(n.getEventsApplied() + count);
            nodes.save(n);
        });
        return new PushResponse(applied, error);
    }

    private void applyEvent(SyncNode node, Event e) {
        String table = e.table();
        boolean owned = SyncTables.EDGE_OWNED.contains(table);
        if (!owned && !SyncTables.EDGE_UPDATES_ONLY.contains(table)) {
            throw new IllegalArgumentException("Tabla no sincronizable: " + table);
        }

        if ("cash_register".equals(table)) {
            // Solo el saldo de SU caja.
            if (!Objects.equals(e.id(), node.getCashRegisterId()) || e.row() == null) {
                throw new IllegalArgumentException("La caja solo puede informar el saldo de su propia caja.");
            }
            codec.updateById("cash_register", e.id(), RowCodec.pick(e.row(), List.of("balance")));
            return;
        }

        Map<String, Object> row = e.row();
        if (row != null && codec.columns(table).containsKey("sede_id") && row.get("sede_id") != null
                && !Objects.equals(RowCodec.asLong(row.get("sede_id")), node.getSedeId())) {
            throw new IllegalArgumentException("La fila pertenece a otra sede.");
        }

        switch (table) {
            case "clientes" -> {
                if (row == null) return; // los clientes no se borran desde la caja
                // Se emparejan por documento; gana la versión editada más recientemente.
                codec.upsert(table, row, List.of("sede_id", "doc_type", "numero"), List.of("id"), null,
                        "t.updated_at < excluded.updated_at");
                return;
            }
            case "comprobante_series" -> {
                if (row == null) return;
                codec.upsert(table, row, List.of("tipo_doc", "serie"), List.of("id"), null,
                        "t.ultimo_numero < excluded.ultimo_numero");
                return;
            }
            default -> { }
        }

        // Tablas con ID del rango de la caja.
        long base = SyncTables.idBase(node.getId());
        if (e.id() == null || e.id() < base || e.id() >= base + SyncTables.ID_RANGE) {
            throw new IllegalArgumentException("ID fuera del rango de esta caja.");
        }
        if ("D".equals(e.op())) {
            jdbc.update("DELETE FROM " + table + " WHERE id = ?", e.id());
            return;
        }
        if (row == null) {
            throw new IllegalArgumentException("Evento sin datos.");
        }

        switch (table) {
            case "stock_movements" -> {
                boolean isNew = !exists(table, e.id());
                codec.upsert(table, row, List.of("id"), null, null, null);
                if (isNew) {
                    long qty = RowCodec.asLong(row.get("quantity"));
                    long delta = "INPUT".equals(row.get("type")) ? qty : -qty;
                    jdbc.update("UPDATE products SET stock = stock + ? WHERE id = ?",
                            delta, RowCodec.asLong(row.get("product_id")));
                }
            }
            case "order_items" -> {
                boolean isNew = !exists(table, e.id());
                codec.upsert(table, row, List.of("id"), null, null, null);
                if (isNew) {
                    String status = jdbc.query("SELECT status FROM orders WHERE id = ?",
                            rs -> rs.next() ? rs.getString(1) : null, RowCodec.asLong(row.get("order_id")));
                    if (!"CANCELLED".equals(status)) {
                        jdbc.update("UPDATE products SET total_sold = COALESCE(total_sold, 0) + ? WHERE id = ?",
                                RowCodec.asLong(row.get("quantity")), RowCodec.asLong(row.get("product_id")));
                    }
                }
            }
            case "orders" -> {
                String prev = jdbc.query("SELECT status FROM orders WHERE id = ?",
                        rs -> rs.next() ? rs.getString(1) : null, e.id());
                codec.upsert(table, row, List.of("id"), null, null, null);
                if (prev != null && !"CANCELLED".equals(prev) && "CANCELLED".equals(row.get("status"))) {
                    jdbc.update("""
                            UPDATE products p SET total_sold = GREATEST(0, COALESCE(p.total_sold, 0) - oi.quantity)
                            FROM order_items oi WHERE oi.order_id = ? AND oi.product_id = p.id
                            """, e.id());
                }
            }
            case "comprobantes" -> applyComprobante(e.id(), row);
            default -> codec.upsert(table, row, List.of("id"), null, null, null);
        }
    }

    /**
     * La caja crea el comprobante (con su serie y correlativo) y puede pedir anularlo.
     * Todo lo demás (estado ante SUNAT, CDR, hash) lo escribe solo la nube.
     */
    private void applyComprobante(long id, Map<String, Object> row) {
        String cloudEstado = jdbc.query("SELECT estado FROM comprobantes WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null, id);
        if (cloudEstado == null) {
            codec.upsert("comprobantes", row, List.of("id"),
                    List.of("envio_id", "anulacion_envio_id"), null, null);
            return;
        }
        String edgeEstado = String.valueOf(row.get("estado"));
        if (!"ANULADO".equals(edgeEstado) && !"ANULACION_PENDIENTE".equals(edgeEstado)) {
            return; // nada que la caja pueda cambiar
        }
        if (CANCELABLE_LOCALLY.contains(cloudEstado)) {
            jdbc.update("UPDATE comprobantes SET estado = 'ANULADO', descripcion_sunat = ?, updated_at = ? WHERE id = ?",
                    "Anulado antes de ser informado a SUNAT.", java.sql.Timestamp.valueOf(LocalDateTime.now()), id);
        } else if ("ACEPTADO".equals(cloudEstado)) {
            // Ya informado: la nube pide la baja a SUNAT (SunatScheduler reintenta las pendientes).
            jdbc.update("UPDATE comprobantes SET estado = 'ANULACION_PENDIENTE', updated_at = ? WHERE id = ?",
                    java.sql.Timestamp.valueOf(LocalDateTime.now()), id);
        } else if ("ENVIADO_RESUMEN".equals(cloudEstado)) {
            // La caja reintentará el evento cuando SUNAT responda el resumen.
            throw new IllegalStateException("La boleta se está informando a SUNAT; se reintentará la anulación.");
        }
    }

    private boolean exists(String table, long id) {
        return Boolean.TRUE.equals(jdbc.query("SELECT 1 FROM " + table + " WHERE id = ?", (org.springframework.jdbc.core.ResultSetExtractor<Boolean>) rs -> rs.next(), id));
    }

    // ── Pull: foto de datos para la caja ─────────────────────────────────────

    public PullResponse snapshot(SyncNode node) {
        long sede = node.getSedeId();
        long base = SyncTables.idBase(node.getId());
        return tx.execute(s -> {
            Map<String, List<Map<String, Object>>> t = new LinkedHashMap<>();
            t.put("sedes", codec.query("sedes", "SELECT * FROM sedes WHERE id = ?", sede));
            t.put("roles", codec.query("roles", "SELECT * FROM roles"));
            t.put("permissions", codec.query("permissions", "SELECT * FROM permissions"));
            t.put("role_permissions", codec.query("role_permissions", "SELECT * FROM role_permissions"));
            t.put("users", codec.query("users", "SELECT * FROM users WHERE sede_id = ? OR sede_id IS NULL", sede));
            t.put("categories", codec.query("categories", "SELECT * FROM categories WHERE sede_id = ?", sede));
            t.put("products", codec.query("products", "SELECT * FROM products WHERE sede_id = ?", sede));
            t.put("product_images", codec.query("product_images",
                    "SELECT pi.* FROM product_images pi JOIN products p ON p.id = pi.product_id WHERE p.sede_id = ?", sede));
            t.put("cash_register", codec.query("cash_register", "SELECT * FROM cash_register WHERE sede_id = ?", sede));
            t.put("outflow_reasons", codec.query("outflow_reasons", "SELECT * FROM outflow_reasons"));
            t.put("store_config", codec.query("store_config", "SELECT * FROM store_config"));
            t.put("clientes", codec.query("clientes", "SELECT * FROM clientes WHERE sede_id = ?", sede));
            t.put("comprobante_series", codec.query("comprobante_series", """
                    SELECT cs.* FROM comprobante_series cs JOIN cash_register cr ON cr.id = ?
                    WHERE cs.serie IN (cr.serie_boleta, cr.serie_factura, cr.serie_recibo)
                    """, node.getCashRegisterId()));
            // Estado SUNAT de los comprobantes de esta caja que cambiaron en los últimos 7 días.
            t.put("comprobantes", codec.query("comprobantes",
                    "SELECT * FROM comprobantes WHERE id >= ? AND id < ? AND updated_at > ?",
                    base, base + SyncTables.ID_RANGE,
                    java.sql.Timestamp.valueOf(LocalDateTime.now().minusDays(7))));
            return new PullResponse(LocalDateTime.now().toString(), t);
        });
    }

    // ── Utilidades ───────────────────────────────────────────────────────────

    private String newToken() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
