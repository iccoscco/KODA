package com.yisus.store_backend.sede.bootstrap;

import com.yisus.store_backend.sede.model.Sede;
import com.yisus.store_backend.sede.repository.SedeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Paso a multisede (idempotente, corre en cada arranque antes que los demás bootstraps):
 * <ol>
 *   <li>Si no hay sedes, crea la "Sede Principal" (las series son de cada caja).</li>
 *   <li>Asigna esa sede a todo registro que aún no tenga (datos previos a multisede).</li>
 *   <li>Asigna esa sede a los usuarios sin sede, menos al SUPERADMIN (que ve todas).</li>
 *   <li>Quita las restricciones UNIQUE globales de nombre/SKU: ahora son únicas por sede.</li>
 * </ol>
 */
@Component
// En la caja instalada (perfil edge) los datos maestros llegan de la nube por sincronización.
@org.springframework.context.annotation.Profile("!edge")
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class SedeMigration implements ApplicationRunner {

    private static final List<String> TABLES_WITH_SEDE = List.of(
            "categories", "products", "cash_register", "orders", "comprobantes", "sunat_envios");

    private final SedeRepository sedeRepository;
    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Sede principal = sedeRepository.findFirstByOrderByIdAsc().orElseGet(() -> {
            Sede s = sedeRepository.save(Sede.builder()
                    .nombre("Sede Principal")
                    .codigoEstablecimiento("0000")
                    .isActive(true)
                    .build());
            log.info("Multisede: creada la sede '{}' (id {})", s.getNombre(), s.getId());
            return s;
        });

        for (String table : TABLES_WITH_SEDE) {
            int n = jdbc.update("UPDATE " + table + " SET sede_id = ? WHERE sede_id IS NULL", principal.getId());
            if (n > 0) {
                log.info("Multisede: {} fila(s) de {} asignadas a '{}'", n, table, principal.getNombre());
            }
        }

        int users = jdbc.update("""
                UPDATE users SET sede_id = ?
                WHERE sede_id IS NULL
                  AND (role_id IS NULL OR role_id NOT IN (SELECT id FROM roles WHERE name = 'SUPERADMIN'))
                """, principal.getId());
        if (users > 0) {
            log.info("Multisede: {} usuario(s) asignados a '{}'", users, principal.getNombre());
        }
        // El superadmin nunca queda atado a una sede.
        jdbc.update("UPDATE users SET sede_id = NULL WHERE role_id IN (SELECT id FROM roles WHERE name = 'SUPERADMIN')");

        dropSingleColumnUnique("products", "name");
        dropSingleColumnUnique("products", "sku");
        dropSingleColumnUnique("categories", "name");
    }

    /** Elimina la restricción UNIQUE de una sola columna (la global anterior a multisede). */
    private void dropSingleColumnUnique(String table, String column) {
        List<String> names = jdbc.queryForList("""
                SELECT con.conname
                FROM pg_constraint con
                JOIN pg_class rel ON rel.oid = con.conrelid
                JOIN pg_attribute att ON att.attrelid = rel.oid AND att.attnum = con.conkey[1]
                WHERE rel.relname = ? AND con.contype = 'u'
                  AND array_length(con.conkey, 1) = 1 AND att.attname = ?
                """, String.class, table, column);
        for (String name : names) {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS \"" + name.replace("\"", "") + "\"");
            log.info("Multisede: eliminada la restricción única global {}.{} ({})", table, column, name);
        }
    }
}
