package com.yisus.store_backend.sync.edge;

import com.yisus.store_backend.sync.SyncTables;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tablas propias de la sincronización en el SQLite de la caja y su preparación.
 *
 * <ul>
 *   <li>{@code sync_state}: clave/valor (nodo, token, URL de la nube, última sincronización...).</li>
 *   <li>{@code sync_outbox}: bandeja de salida. La llenan triggers de SQLite en la MISMA
 *       transacción que la venta: si la venta se guardó, su envío pendiente también.
 *       Una fila se borra solo cuando la nube confirma que la aplicó.</li>
 * </ul>
 */
@Slf4j
public class EdgeLocalStore {

    public static final String K_NODE_ID = "node_id";
    public static final String K_TOKEN = "token";
    public static final String K_CLOUD_URL = "cloud_url";
    public static final String K_SEDE_ID = "sede_id";
    public static final String K_CASH_REGISTER_ID = "cash_register_id";
    public static final String K_LAST_PUSH_AT = "last_push_at";
    public static final String K_LAST_PULL_AT = "last_pull_at";
    public static final String K_LAST_ERROR = "last_error";
    /** Mientras exista, los triggers no anotan cambios (se está aplicando lo que bajó de la nube). */
    public static final String K_MUTE = "mute";

    private static final Pattern ID_COLUMN = Pattern.compile("\\(\\s*id\\s+integer\\s*,", Pattern.CASE_INSENSITIVE);
    private static final Pattern PK_CONSTRAINT = Pattern.compile(",\\s*primary\\s+key\\s*\\(\\s*id\\s*\\)", Pattern.CASE_INSENSITIVE);

    private final JdbcTemplate jdbc;

    public EdgeLocalStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void createTables() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS sync_state (k TEXT PRIMARY KEY, v TEXT)");
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS sync_outbox (
                    seq INTEGER PRIMARY KEY AUTOINCREMENT,
                    tbl TEXT NOT NULL,
                    row_id INTEGER NOT NULL,
                    op TEXT NOT NULL,
                    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%f', 'now')))
                """);
    }

    /**
     * Índices únicos de las claves naturales que se sincronizan. Hibernate no los crea en SQLite
     * (solo en Postgres) y el INSERT ... ON CONFLICT los necesita. Idempotente.
     */
    public void createNaturalKeyIndexes() {
        if (tableSql("clientes") != null) {
            jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_edge_clientes_doc ON clientes (sede_id, doc_type, numero)");
        }
        if (tableSql("comprobante_series") != null) {
            jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_edge_comprobante_series ON comprobante_series (tipo_doc, serie)");
        }
    }

    // ── Estado ───────────────────────────────────────────────────────────────

    public Optional<String> get(String key) {
        List<String> v = jdbc.queryForList("SELECT v FROM sync_state WHERE k = ?", String.class, key);
        return v.isEmpty() ? Optional.empty() : Optional.ofNullable(v.get(0));
    }

    public void put(String key, String value) {
        if (value == null) {
            jdbc.update("DELETE FROM sync_state WHERE k = ?", key);
        } else {
            jdbc.update("INSERT INTO sync_state (k, v) VALUES (?, ?) ON CONFLICT (k) DO UPDATE SET v = excluded.v", key, value);
        }
    }

    public boolean isRegistered() {
        return get(K_NODE_ID).isPresent() && get(K_TOKEN).isPresent();
    }

    public long pendingCount() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM sync_outbox", Long.class);
        return n == null ? 0 : n;
    }

    public record OutboxEntry(long seq, String table, long rowId, String op) {}

    public List<OutboxEntry> nextBatch(int limit) {
        return jdbc.query("SELECT seq, tbl, row_id, op FROM sync_outbox ORDER BY seq LIMIT ?",
                (rs, i) -> new OutboxEntry(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4)), limit);
    }

    public void deleteSeqs(List<Long> seqs) {
        for (Long s : seqs) {
            jdbc.update("DELETE FROM sync_outbox WHERE seq = ?", s);
        }
    }

    /** Stock que la caja descontó/sumó y la nube todavía no recibió, por producto. */
    public Map<Long, Long> pendingStockDelta() {
        Map<Long, Long> out = new java.util.HashMap<>();
        jdbc.query("""
                SELECT product_id, SUM(CASE WHEN type = 'INPUT' THEN quantity ELSE -quantity END)
                FROM stock_movements
                WHERE id IN (SELECT row_id FROM sync_outbox WHERE tbl = 'stock_movements')
                GROUP BY product_id
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> { out.put(rs.getLong(1), rs.getLong(2)); });
        return out;
    }

    public boolean hasPending(String table, long rowId) {
        return Boolean.TRUE.equals(jdbc.query("SELECT 1 FROM sync_outbox WHERE tbl = ? AND row_id = ? LIMIT 1",
                (org.springframework.jdbc.core.ResultSetExtractor<Boolean>) rs -> rs.next(), table, rowId));
    }

    // ── Preparación al vincular ──────────────────────────────────────────────

    /** true si la caja todavía no registró ninguna operación (se puede vincular). */
    public boolean hasNoLocalOperations() {
        for (String t : SyncTables.EDGE_OWNED) {
            if (!tableExists(t)) continue;
            Long n = jdbc.queryForObject("SELECT count(*) FROM " + t, Long.class);
            if (n != null && n > 0) return false;
        }
        return true;
    }

    /**
     * Las tablas que genera la caja pasan a AUTOINCREMENT y empiezan en el rango de IDs del nodo,
     * para que sus IDs no choquen nunca con los de la nube ni con los de otra caja.
     * Solo se hace con las tablas vacías (al vincular).
     */
    public void prepareIdRanges(long idBase) {
        for (String t : SyncTables.EDGE_OWNED) {
            String sql = tableSql(t);
            if (sql == null) {
                throw new IllegalStateException("Falta la tabla " + t + " en la base local.");
            }
            if (!sql.toLowerCase().contains("autoincrement")) {
                Matcher id = ID_COLUMN.matcher(sql);
                Matcher pk = PK_CONSTRAINT.matcher(sql);
                if (!id.find() || !pk.find()) {
                    throw new IllegalStateException("No se reconoce la estructura de la tabla " + t + ": " + sql);
                }
                String rebuilt = PK_CONSTRAINT.matcher(
                        ID_COLUMN.matcher(sql).replaceFirst("(id integer primary key autoincrement,")).replaceFirst("");
                List<String> indexes = jdbc.queryForList(
                        "SELECT sql FROM sqlite_master WHERE type = 'index' AND tbl_name = ? AND sql IS NOT NULL",
                        String.class, t);
                jdbc.execute("DROP TABLE " + t);
                jdbc.execute(rebuilt);
                indexes.forEach(jdbc::execute);
            }
            jdbc.update("DELETE FROM sqlite_sequence WHERE name = ?", t);
            jdbc.update("INSERT INTO sqlite_sequence (name, seq) VALUES (?, ?)", t, idBase);
        }
        log.info("Rangos de ID preparados desde {}", idBase);
    }

    /** Triggers que anotan en la bandeja de salida cada cambio de la caja. Idempotente. */
    public void createTriggers() {
        String notMuted = "NOT EXISTS (SELECT 1 FROM sync_state WHERE k = '" + K_MUTE + "')";
        for (String t : SyncTables.EDGE_OWNED) {
            jdbc.execute("CREATE TRIGGER IF NOT EXISTS koda_sync_ins_" + t + " AFTER INSERT ON " + t
                    + " WHEN " + notMuted
                    + " BEGIN INSERT INTO sync_outbox (tbl, row_id, op) VALUES ('" + t + "', NEW.id, 'U'); END");
            jdbc.execute("CREATE TRIGGER IF NOT EXISTS koda_sync_upd_" + t + " AFTER UPDATE ON " + t
                    + " WHEN " + notMuted
                    + " BEGIN INSERT INTO sync_outbox (tbl, row_id, op) VALUES ('" + t + "', NEW.id, 'U'); END");
            jdbc.execute("CREATE TRIGGER IF NOT EXISTS koda_sync_del_" + t + " AFTER DELETE ON " + t
                    + " WHEN " + notMuted
                    + " BEGIN INSERT INTO sync_outbox (tbl, row_id, op) VALUES ('" + t + "', OLD.id, 'D'); END");
        }
        // Saldo de la propia caja (lo mueven las ventas y egresos).
        jdbc.execute("CREATE TRIGGER IF NOT EXISTS koda_sync_upd_cash_register AFTER UPDATE OF balance ON cash_register"
                + " WHEN " + notMuted + " AND NEW.id = (SELECT CAST(v AS INTEGER) FROM sync_state WHERE k = '"
                + K_CASH_REGISTER_ID + "')"
                + " BEGIN INSERT INTO sync_outbox (tbl, row_id, op) VALUES ('cash_register', NEW.id, 'U'); END");
    }

    public void mute() {
        put(K_MUTE, "1");
    }

    public void unmute() {
        put(K_MUTE, null);
    }

    private boolean tableExists(String t) {
        return tableSql(t) != null;
    }

    private String tableSql(String t) {
        List<String> s = jdbc.queryForList("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = ?", String.class, t);
        return s.isEmpty() ? null : s.get(0);
    }
}
