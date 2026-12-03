package com.yisus.store_backend.sync.edge;

import com.yisus.store_backend.StoreBackendApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guardia de las migraciones de la caja instalada (SQLite, db/edge).
 *
 * <p>Levanta la app en perfil edge dos veces: una creando el esquema desde las entidades
 * (Hibernate) y otra con las migraciones Flyway. Si una entidad tiene una tabla o columna
 * que las migraciones no crean, falla y dice cuál: hay que agregar un V&lt;n&gt;__*.sql.
 * No necesita Postgres ni Redis.
 */
class EdgeSchemaMigrationTest {

    @Test
    void lasMigracionesCubrenTodasLasEntidades(@TempDir Path tmp) throws Exception {
        Map<String, Set<String>> fromEntities = schemaOf(tmp.resolve("hibernate"),
                "--spring.flyway.enabled=false", "--spring.jpa.hibernate.ddl-auto=create");
        Map<String, Set<String>> fromMigrations = schemaOf(tmp.resolve("flyway"));

        List<String> missing = new ArrayList<>();
        fromEntities.forEach((table, cols) -> {
            Set<String> migrated = fromMigrations.get(table);
            if (migrated == null) {
                missing.add("tabla " + table);
            } else {
                cols.stream().filter(c -> !migrated.contains(c)).forEach(c -> missing.add("columna " + table + "." + c));
            }
        });
        assertTrue(missing.isEmpty(),
                "Faltan migraciones en src/main/resources/db/edge para: " + missing);
    }

    private static Map<String, Set<String>> schemaOf(Path dataDir, String... extraArgs) throws Exception {
        List<String> args = new ArrayList<>(List.of(
                "--server.port=0",
                "--koda.sync.interval-ms=3600000",
                "--koda.backup.cron=-"));
        args.addAll(List.of(extraArgs));
        java.nio.file.Files.createDirectories(dataDir);
        System.setProperty("KODA_DATA_DIR", dataDir.toString());
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(StoreBackendApplication.class)
                .profiles("edge")
                .run(args.toArray(String[]::new))) {
            // solo hace falta que arranque: el esquema queda en dataDir/koda.db
        } finally {
            System.clearProperty("KODA_DATA_DIR");
        }
        Map<String, Set<String>> schema = new TreeMap<>();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + dataDir.resolve("koda.db"));
             Statement st = c.createStatement()) {
            List<String> tables = new ArrayList<>();
            try (ResultSet rs = st.executeQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' "
                            + "AND name NOT LIKE 'flyway_%'")) {
                while (rs.next()) tables.add(rs.getString(1));
            }
            for (String t : tables) {
                Set<String> cols = new TreeSet<>();
                try (ResultSet rs = st.executeQuery("SELECT name FROM pragma_table_info('" + t + "')")) {
                    while (rs.next()) cols.add(rs.getString(1).toLowerCase());
                }
                schema.put(t.toLowerCase(), cols);
            }
        }
        return schema;
    }
}
