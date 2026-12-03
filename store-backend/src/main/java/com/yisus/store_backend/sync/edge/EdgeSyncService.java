package com.yisus.store_backend.sync.edge;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yisus.store_backend.sync.RowCodec;
import com.yisus.store_backend.sync.SyncProtocol;
import com.yisus.store_backend.sync.SyncProtocol.CashRegisterOption;
import com.yisus.store_backend.sync.SyncProtocol.Credentials;
import com.yisus.store_backend.sync.SyncProtocol.Event;
import com.yisus.store_backend.sync.SyncProtocol.PullResponse;
import com.yisus.store_backend.sync.SyncProtocol.PushRequest;
import com.yisus.store_backend.sync.SyncProtocol.PushResponse;
import com.yisus.store_backend.sync.SyncProtocol.RegisterRequest;
import com.yisus.store_backend.sync.SyncProtocol.RegisterResponse;
import com.yisus.store_backend.sync.SyncTables;
import com.yisus.store_backend.sync.edge.EdgeLocalStore.OutboxEntry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * Lado caja de la sincronización. Ciclo cada pocos segundos:
 * <ol>
 *   <li><b>Push</b>: manda la bandeja de salida en orden; borra solo lo que la nube confirmó.</li>
 *   <li><b>Pull</b>: baja la foto de catálogo/usuarios/config y la aplica en una sola transacción.</li>
 * </ol>
 * Sin internet el ciclo falla sin efectos: la caja sigue vendiendo contra SQLite y la bandeja crece.
 */
@Service
@Profile("edge")
@Slf4j
public class EdgeSyncService {

    private static final int BATCH = 200;

    private final JdbcTemplate jdbc;
    private final RowCodec codec;
    private final EdgeLocalStore store;
    private final TransactionTemplate tx;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final ReentrantLock cycleLock = new ReentrantLock();

    private final long pullIntervalMs;
    private final java.nio.file.Path uploadDir;
    private volatile boolean online;
    private volatile Instant lastPullAttempt = Instant.EPOCH;

    public EdgeSyncService(JdbcTemplate jdbc,
                           PlatformTransactionManager txManager,
                           @Value("${koda.sync.pull-interval-ms:60000}") long pullIntervalMs,
                           @Value("${file.upload-dir:uploads}") String uploadDir) {
        this.jdbc = jdbc;
        this.codec = new RowCodec(jdbc, true);
        this.store = new EdgeLocalStore(jdbc);
        this.tx = new TransactionTemplate(txManager);
        this.pullIntervalMs = pullIntervalMs;
        this.uploadDir = java.nio.file.Path.of(uploadDir).toAbsolutePath().normalize();
    }

    /** Al arrancar (con el esquema de Hibernate ya creado/actualizado). */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    void init() {
        store.createTables();
        store.createNaturalKeyIndexes();
        if (store.isRegistered()) {
            store.createTriggers();
        }
        store.unmute(); // por si se cortó la luz a mitad de un pull
    }

    // ── Vinculación ──────────────────────────────────────────────────────────

    public List<CashRegisterOption> cashRegisters(String cloudUrl, String email, String password) {
        String url = normalize(cloudUrl);
        try {
            return List.of(post(url, "/sync/cash-registers", new Credentials(email, password),
                    CashRegisterOption[].class, null));
        } catch (IOException e) {
            throw new UncheckedIO(e);
        }
    }

    public void setup(String cloudUrl, String email, String password, Long cashRegisterId,
                      String deviceName, boolean replace) {
        cycleLock.lock();
        try {
            if (store.isRegistered()) {
                throw new IllegalStateException("Esta caja ya está vinculada.");
            }
            if (!store.hasNoLocalOperations()) {
                throw new IllegalStateException("La base local ya tiene operaciones; no se puede vincular.");
            }
            String url = normalize(cloudUrl);
            RegisterResponse r;
            try {
                r = post(url, "/sync/register",
                        new RegisterRequest(email, password, cashRegisterId, deviceName, replace),
                        RegisterResponse.class, null);
            } catch (IOException e) {
                throw new UncheckedIO(e);
            }
            store.prepareIdRanges(r.idBase());
            store.createNaturalKeyIndexes();
            codec.clearCache();
            store.put(EdgeLocalStore.K_CLOUD_URL, url);
            store.put(EdgeLocalStore.K_SEDE_ID, String.valueOf(r.sedeId()));
            store.put(EdgeLocalStore.K_CASH_REGISTER_ID, String.valueOf(r.cashRegisterId()));
            store.put(EdgeLocalStore.K_NODE_ID, String.valueOf(r.nodeId()));
            store.put(EdgeLocalStore.K_TOKEN, r.token());
            store.createTriggers();
            log.info("Caja vinculada a {} como nodo {} (caja {}, sede {})", url, r.nodeId(), r.cashRegisterId(), r.sedeId());
            try {
                pull();
            } catch (IOException e) {
                throw new UncheckedIO(e);
            }
        } finally {
            cycleLock.unlock();
        }
    }

    // ── Ciclo ────────────────────────────────────────────────────────────────

    @Scheduled(fixedDelayString = "${koda.sync.interval-ms:10000}", initialDelay = 5000)
    public void scheduledCycle() {
        if (store.isRegistered()) {
            runCycle(false);
        }
    }

    /** Push y, si toca (o se fuerza), pull. Nunca lanza: deja el error en el estado. */
    public void runCycle(boolean forcePull) {
        if (!cycleLock.tryLock()) {
            return;
        }
        try {
            boolean drained = push();
            if (drained && (forcePull || Instant.now().isAfter(lastPullAttempt.plusMillis(pullIntervalMs)))) {
                lastPullAttempt = Instant.now();
                pull();
            }
            online = true;
            store.put(EdgeLocalStore.K_LAST_ERROR, null);
        } catch (IOException e) {
            online = false;
            store.put(EdgeLocalStore.K_LAST_ERROR, "Sin conexión con la nube: " + e.getMessage());
        } catch (CloudRejected e) {
            online = true;
            store.put(EdgeLocalStore.K_LAST_ERROR, e.getMessage());
            log.warn("Sincronización: {}", e.getMessage());
        } catch (RuntimeException e) {
            online = true;
            store.put(EdgeLocalStore.K_LAST_ERROR, e.toString());
            log.error("Sincronización falló", e);
        } finally {
            cycleLock.unlock();
        }
    }

    /** Envía la bandeja hasta vaciarla. true si quedó vacía. */
    boolean push() throws IOException {
        while (true) {
            List<OutboxEntry> batch = store.nextBatch(BATCH);
            if (batch.isEmpty()) {
                return true;
            }
            // Una fila puede tener varios cambios en cola: se manda una vez, con su estado actual,
            // en la posición del primero (así los padres siguen llegando antes que los hijos).
            Map<String, List<Long>> covered = new LinkedHashMap<>();
            for (OutboxEntry e : batch) {
                covered.computeIfAbsent(e.table() + "#" + e.rowId(), k -> new ArrayList<>()).add(e.seq());
            }
            List<Event> events = new ArrayList<>();
            List<List<Long>> seqsPerEvent = new ArrayList<>();
            for (Map.Entry<String, List<Long>> c : covered.entrySet()) {
                String[] parts = c.getKey().split("#");
                String table = parts[0];
                long id = Long.parseLong(parts[1]);
                Map<String, Object> row = codec.findById(table, id);
                if ("cash_register".equals(table) && row != null) {
                    row = RowCodec.pick(row, List.of("id", "balance"));
                }
                events.add(row == null ? new Event(table, "D", id, null) : new Event(table, "U", id, row));
                seqsPerEvent.add(c.getValue());
            }
            PushResponse res = postAuth("/sync/push", new PushRequest(events), PushResponse.class);
            List<Long> done = new ArrayList<>();
            for (int i = 0; i < res.applied(); i++) {
                done.addAll(seqsPerEvent.get(i));
            }
            store.deleteSeqs(done);
            store.put(EdgeLocalStore.K_LAST_PUSH_AT, Instant.now().toString());
            if (res.applied() < events.size()) {
                throw new CloudRejected("La nube rechazó un cambio (" + store.pendingCount()
                        + " pendientes): " + res.error());
            }
        }
    }

    /** Baja la foto de la nube y la aplica en una transacción. */
    void pull() throws IOException {
        PullResponse snap = getAuth("/sync/pull", PullResponse.class);
        long ownRegister = Long.parseLong(store.get(EdgeLocalStore.K_CASH_REGISTER_ID).orElseThrow());
        tx.executeWithoutResult(s -> {
            store.mute();
            try {
                applySnapshot(snap.tables(), ownRegister);
            } finally {
                store.unmute();
            }
        });
        store.put(EdgeLocalStore.K_LAST_PULL_AT, Instant.now().toString());
        downloadMissingMedia(snap.tables());
    }

    /**
     * Baja las imágenes (fotos de productos, logo, avatares) que la caja aún no tiene.
     * El logo también se usa al imprimir el comprobante. Si una falla, se reintenta en el próximo pull.
     */
    private void downloadMissingMedia(Map<String, List<Map<String, Object>>> tables) {
        Set<String> urls = new java.util.LinkedHashSet<>();
        collect(tables.get("product_images"), "url", urls);
        collect(tables.get("store_config"), "logo_url", urls);
        collect(tables.get("users"), "avatar_url", urls);
        String cloud = store.get(EdgeLocalStore.K_CLOUD_URL).orElseThrow();
        for (String url : urls) {
            java.nio.file.Path target = uploadDir.resolve(url.substring("/uploads/".length())).normalize();
            if (!target.startsWith(uploadDir) || java.nio.file.Files.exists(target)) {
                continue;
            }
            try {
                HttpResponse<byte[]> res = http.send(HttpRequest.newBuilder(URI.create(cloud + url))
                        .timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() != 200) {
                    log.debug("Imagen {} no disponible en la nube ({})", url, res.statusCode());
                    continue;
                }
                java.nio.file.Files.createDirectories(target.getParent());
                java.nio.file.Path tmp = target.resolveSibling(target.getFileName() + ".part");
                java.nio.file.Files.write(tmp, res.body());
                java.nio.file.Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                log.debug("No se pudo bajar la imagen {}: {}", url, e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static void collect(List<Map<String, Object>> rows, String column, Set<String> out) {
        if (rows == null) return;
        for (Map<String, Object> r : rows) {
            Object v = r.get(column);
            if (v instanceof String u && u.startsWith("/uploads/") && !u.contains("..")) {
                out.add(u);
            }
        }
    }

    private void applySnapshot(Map<String, List<Map<String, Object>>> tables, long ownRegister) {
        Map<Long, Long> pendingStock = store.pendingStockDelta();
        for (String table : SyncTables.PULLED) {
            List<Map<String, Object>> rows = tables.get(table);
            if (rows == null) continue;
            switch (table) {
                case "role_permissions" -> {
                    jdbc.update("DELETE FROM role_permissions");
                    rows.forEach(r -> codec.upsert(table, r, List.of("role_id", "permission_id"), null, null, null));
                }
                case "users" -> {
                    rows.forEach(r -> codec.upsert(table, r, List.of("id"), null, null, null));
                    // Usuarios que ya no vienen (borrados o movidos de sede): no pueden entrar en esta caja.
                    Set<Long> ids = rows.stream().map(r -> RowCodec.asLong(r.get("id"))).collect(Collectors.toSet());
                    jdbc.query("SELECT id FROM users", (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                        long id = rs.getLong(1);
                        if (!ids.contains(id)) {
                            jdbc.update("UPDATE users SET is_active = 0 WHERE id = ?", id);
                        }
                    });
                }
                case "products" -> rows.forEach(r -> {
                    Map<String, Object> row = new LinkedHashMap<>(r);
                    long id = RowCodec.asLong(row.get("id"));
                    long delta = pendingStock.getOrDefault(id, 0L);
                    if (delta != 0 && row.get("stock") != null) {
                        // Stock de la nube + lo que esta caja movió y aún no envió.
                        row.put("stock", RowCodec.asLong(row.get("stock")) + delta);
                    }
                    codec.upsert(table, row, List.of("id"), null, null, null);
                });
                case "cash_register" -> rows.forEach(r -> {
                    boolean own = RowCodec.asLong(r.get("id")) == ownRegister;
                    // El saldo de esta caja lo lleva la caja (la nube solo lo recibe).
                    codec.upsert(table, r, List.of("id"), null, own ? List.of("balance") : null, null);
                });
                case "clientes" -> rows.forEach(r -> codec.upsert(table, r,
                        List.of("sede_id", "doc_type", "numero"), List.of("id"), null,
                        "t.updated_at < excluded.updated_at"));
                case "comprobante_series" -> rows.forEach(r -> codec.upsert(table, r,
                        List.of("tipo_doc", "serie"), List.of("id"), null,
                        "t.ultimo_numero < excluded.ultimo_numero"));
                case "comprobantes" -> rows.forEach(r -> {
                    long id = RowCodec.asLong(r.get("id"));
                    // Si la caja tiene un cambio sin enviar (p. ej. una anulación), espera a enviarlo.
                    if (!store.hasPending("comprobantes", id)) {
                        codec.updateById(table, id, RowCodec.pick(r, SyncTables.COMPROBANTE_SUNAT_FIELDS));
                    }
                });
                default -> rows.forEach(r -> codec.upsert(table, r, List.of("id"), null, null, null));
            }
        }
    }

    // ── Estado ───────────────────────────────────────────────────────────────

    public record Status(boolean registered, Long nodeId, Long sedeId, Long cashRegisterId, String cloudUrl,
                         boolean online, long pending, String lastPushAt, String lastPullAt, String lastError) {}

    public Status status() {
        boolean reg = store.isRegistered();
        return new Status(reg,
                store.get(EdgeLocalStore.K_NODE_ID).map(Long::valueOf).orElse(null),
                store.get(EdgeLocalStore.K_SEDE_ID).map(Long::valueOf).orElse(null),
                store.get(EdgeLocalStore.K_CASH_REGISTER_ID).map(Long::valueOf).orElse(null),
                store.get(EdgeLocalStore.K_CLOUD_URL).orElse(null),
                reg && online,
                store.pendingCount(),
                store.get(EdgeLocalStore.K_LAST_PUSH_AT).orElse(null),
                store.get(EdgeLocalStore.K_LAST_PULL_AT).orElse(null),
                store.get(EdgeLocalStore.K_LAST_ERROR).orElse(null));
    }

    // ── HTTP ─────────────────────────────────────────────────────────────────

    /** La nube respondió pero rechazó algo (no es falta de conexión). */
    static class CloudRejected extends RuntimeException {
        CloudRejected(String m) { super(m); }
    }

    private <T> T postAuth(String path, Object body, Class<T> type) throws IOException {
        return post(store.get(EdgeLocalStore.K_CLOUD_URL).orElseThrow(), path, body, type, authHeaders());
    }

    private <T> T getAuth(String path, Class<T> type) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(store.get(EdgeLocalStore.K_CLOUD_URL).orElseThrow() + path))
                .timeout(Duration.ofSeconds(60)).GET();
        authHeaders().forEach(b::header);
        return send(b.build(), type);
    }

    private <T> T post(String baseUrl, String path, Object body, Class<T> type, Map<String, String> headers)
            throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
        if (headers != null) headers.forEach(b::header);
        return send(b.build(), type);
    }

    private <T> T send(HttpRequest req, Class<T> type) throws IOException {
        HttpResponse<byte[]> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrumpido", e);
        }
        if (res.statusCode() / 100 != 2) {
            String msg = new String(res.body());
            try {
                Object m = json.readValue(res.body(), Map.class).get("message");
                if (m != null) msg = m.toString();
            } catch (Exception ignored) { /* cuerpo no JSON */ }
            if (res.statusCode() >= 500 || res.statusCode() == 404 || res.statusCode() == 502 || res.statusCode() == 503) {
                throw new IOException("la nube respondió " + res.statusCode());
            }
            throw new CloudRejected(msg);
        }
        return json.readValue(res.body(), type);
    }

    private Map<String, String> authHeaders() {
        return Map.of(SyncProtocol.HEADER_NODE, store.get(EdgeLocalStore.K_NODE_ID).orElseThrow(),
                SyncProtocol.HEADER_TOKEN, store.get(EdgeLocalStore.K_TOKEN).orElseThrow());
    }

    /** IOException envuelta para los flujos de vinculación (se muestra al usuario). */
    static class UncheckedIO extends RuntimeException {
        UncheckedIO(IOException e) { super("No se pudo conectar con la nube: " + e.getMessage(), e); }
    }

    private static String normalize(String url) {
        if (url == null || url.isBlank()) throw new IllegalArgumentException("Indica la dirección de la nube.");
        String u = url.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (!u.endsWith("/api")) u = u + "/api";
        return u;
    }
}
