package com.yisus.store_backend.sync;

import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Lee y escribe filas de cualquier tabla como mapas columna → valor "de cable" (JSON simple),
 * en Postgres (nube) y en SQLite (caja). Usa los mismos métodos JDBC tipados que Hibernate
 * (setTimestamp, setBigDecimal...) para que lo escrito aquí se lea igual desde las entidades.
 *
 * <p>Formato de cable: entero → número, decimal → texto, booleano → true/false,
 * fecha-hora → "2026-12-02T23:10:00.123", fecha → "2026-12-02", texto → texto.
 */
public class RowCodec {

    public enum Kind { LONG, DECIMAL, BOOL, TIMESTAMP, DATE, DOUBLE, STRING }

    private final JdbcTemplate jdbc;
    private final boolean sqlite;
    private final Map<String, Map<String, Kind>> columnsCache = new ConcurrentHashMap<>();

    public RowCodec(JdbcTemplate jdbc, boolean sqlite) {
        this.jdbc = jdbc;
        this.sqlite = sqlite;
    }

    /** Columnas de la tabla en esta base (vacío si la tabla no existe). Se cachea. */
    public Map<String, Kind> columns(String table) {
        return columnsCache.computeIfAbsent(table, this::loadColumns);
    }

    public void clearCache() {
        columnsCache.clear();
    }

    private Map<String, Kind> loadColumns(String table) {
        Map<String, Kind> cols = new LinkedHashMap<>();
        if (sqlite) {
            jdbc.query("SELECT name, type FROM pragma_table_info(?)",
(org.springframework.jdbc.core.RowCallbackHandler) rs -> { cols.put(rs.getString(1).toLowerCase(Locale.ROOT), kindOf(rs.getString(2))); },
                    table);
        } else {
            jdbc.query("SELECT column_name, data_type FROM information_schema.columns "
                            + "WHERE table_schema = current_schema() AND table_name = ? ORDER BY ordinal_position",
(org.springframework.jdbc.core.RowCallbackHandler) rs -> { cols.put(rs.getString(1).toLowerCase(Locale.ROOT), kindOf(rs.getString(2))); },
                    table);
        }
        return cols;
    }

    static Kind kindOf(String declared) {
        String t = declared == null ? "" : declared.toLowerCase(Locale.ROOT).trim();
        if (t.startsWith("bigint") || t.startsWith("integer") || t.startsWith("int")
                || t.startsWith("smallint") || t.startsWith("tinyint")) return Kind.LONG;
        if (t.startsWith("numeric") || t.startsWith("decimal")) return Kind.DECIMAL;
        if (t.startsWith("bool")) return Kind.BOOL;
        if (t.startsWith("timestamp") || t.startsWith("datetime")) return Kind.TIMESTAMP;
        if (t.equals("date")) return Kind.DATE;
        if (t.startsWith("double") || t.startsWith("float") || t.startsWith("real")) return Kind.DOUBLE;
        return Kind.STRING;
    }

    // ── Lectura ──────────────────────────────────────────────────────────────

    /** Filas de una consulta "SELECT * FROM tabla WHERE ..." en formato de cable. */
    public List<Map<String, Object>> query(String table, String sql, Object... args) {
        Map<String, Kind> kinds = columns(table);
        return jdbc.query(sql, (rs, i) -> readRow(rs, kinds), args);
    }

    public Map<String, Object> findById(String table, long id) {
        List<Map<String, Object>> rows = query(table, "SELECT * FROM " + table + " WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> readRow(ResultSet rs, Map<String, Kind> kinds) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        Map<String, Object> row = new LinkedHashMap<>();
        for (int c = 1; c <= md.getColumnCount(); c++) {
            String name = md.getColumnLabel(c).toLowerCase(Locale.ROOT);
            Kind kind = kinds.getOrDefault(name, Kind.STRING);
            row.put(name, read(rs, c, kind));
        }
        return row;
    }

    private Object read(ResultSet rs, int c, Kind kind) throws SQLException {
        Object v;
        switch (kind) {
            case LONG -> { long x = rs.getLong(c); v = rs.wasNull() ? null : x; }
            case DECIMAL -> { BigDecimal x = rs.getBigDecimal(c); v = x == null ? null : x.toPlainString(); }
            case BOOL -> { boolean x = rs.getBoolean(c); v = rs.wasNull() ? null : x; }
            case TIMESTAMP -> { Timestamp x = rs.getTimestamp(c); v = x == null ? null : x.toLocalDateTime().toString(); }
            case DATE -> { Date x = rs.getDate(c); v = x == null ? null : x.toLocalDate().toString(); }
            case DOUBLE -> { double x = rs.getDouble(c); v = rs.wasNull() ? null : x; }
            default -> v = rs.getString(c);
        }
        return v;
    }

    // ── Escritura ────────────────────────────────────────────────────────────

    /**
     * INSERT ... ON CONFLICT (claves) DO UPDATE. Solo escribe columnas que existen en esta base.
     *
     * @param skip        columnas del cable que no se escriben (p. ej. "id" en tablas de clave natural)
     * @param updateWhere condición SQL opcional para la actualización (p. ej. "t.updated_at < excluded.updated_at")
     * @return filas afectadas
     */
    public int upsert(String table, Map<String, Object> row, List<String> conflictKeys,
                      Collection<String> skip, Collection<String> noUpdate, String updateWhere) {
        Map<String, Kind> kinds = columns(table);
        List<String> cols = row.keySet().stream()
                .filter(kinds::containsKey)
                .filter(c -> skip == null || !skip.contains(c))
                .toList();
        if (cols.isEmpty()) return 0;
        List<String> updatable = cols.stream()
                .filter(c -> !conflictKeys.contains(c))
                .filter(c -> noUpdate == null || !noUpdate.contains(c))
                .toList();
        String sql = "INSERT INTO " + table + " AS t (" + String.join(", ", cols) + ") VALUES ("
                + cols.stream().map(c -> "?").collect(Collectors.joining(", ")) + ") ON CONFLICT ("
                + String.join(", ", conflictKeys) + ") "
                + (updatable.isEmpty()
                    ? "DO NOTHING"
                    : "DO UPDATE SET " + updatable.stream().map(c -> c + " = excluded." + c)
                            .collect(Collectors.joining(", "))
                      + (updateWhere != null ? " WHERE " + updateWhere : ""));
        return jdbc.update(sql, ps -> bindAll(ps, cols, row, kinds, 1));
    }

    /** UPDATE tabla SET cols... WHERE id = ?. */
    public int updateById(String table, long id, Map<String, Object> values) {
        Map<String, Kind> kinds = columns(table);
        List<String> cols = values.keySet().stream().filter(kinds::containsKey).toList();
        if (cols.isEmpty()) return 0;
        String sql = "UPDATE " + table + " SET " + cols.stream().map(c -> c + " = ?")
                .collect(Collectors.joining(", ")) + " WHERE id = ?";
        return jdbc.update(sql, ps -> {
            bindAll(ps, cols, values, kinds, 1);
            ps.setLong(cols.size() + 1, id);
        });
    }

    private void bindAll(PreparedStatement ps, List<String> cols, Map<String, Object> row,
                         Map<String, Kind> kinds, int start) throws SQLException {
        int i = start;
        for (String c : cols) {
            bind(ps, i++, kinds.get(c), row.get(c));
        }
    }

    private void bind(PreparedStatement ps, int i, Kind kind, Object v) throws SQLException {
        if (v == null) {
            ps.setNull(i, switch (kind) {
                case LONG -> Types.BIGINT;
                case DECIMAL -> Types.NUMERIC;
                case BOOL -> Types.BOOLEAN;
                case TIMESTAMP -> Types.TIMESTAMP;
                case DATE -> Types.DATE;
                case DOUBLE -> Types.DOUBLE;
                default -> Types.VARCHAR;
            });
            return;
        }
        switch (kind) {
            case LONG -> ps.setLong(i, v instanceof Number n ? n.longValue() : Long.parseLong(v.toString()));
            case DECIMAL -> ps.setBigDecimal(i, new BigDecimal(v.toString()));
            case BOOL -> ps.setBoolean(i, v instanceof Boolean b ? b : parseBool(v.toString()));
            case TIMESTAMP -> ps.setTimestamp(i, Timestamp.valueOf(LocalDateTime.parse(v.toString())));
            case DATE -> ps.setDate(i, Date.valueOf(LocalDate.parse(v.toString())));
            case DOUBLE -> ps.setDouble(i, v instanceof Number n ? n.doubleValue() : Double.parseDouble(v.toString()));
            default -> ps.setString(i, v.toString());
        }
    }

    private static boolean parseBool(String s) {
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "t".equalsIgnoreCase(s);
    }

    /** Copia del mapa con solo las columnas indicadas (en ese orden). */
    public static Map<String, Object> pick(Map<String, Object> row, List<String> cols) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String c : cols) {
            if (row.containsKey(c)) out.put(c, row.get(c));
        }
        return out;
    }

    public static Long asLong(Object v) {
        if (v == null) return null;
        return v instanceof Number n ? n.longValue() : Long.parseLong(v.toString());
    }

    public static List<String> lower(List<String> in) {
        List<String> out = new ArrayList<>(in.size());
        for (String s : in) out.add(s.toLowerCase(Locale.ROOT));
        return out;
    }
}
