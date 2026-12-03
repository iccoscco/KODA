package com.yisus.store_backend.cliente;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Registra como clientes a quienes ya compraron con documento antes de existir la tabla de
 * clientes (idempotente: solo inserta los que faltan, con el nombre de su compra más reciente).
 */
@Component
// En la caja instalada (perfil edge) los datos maestros llegan de la nube por sincronización.
@org.springframework.context.annotation.Profile("!edge")
@Order(30)
@RequiredArgsConstructor
@Slf4j
public class ClienteBackfill implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        int n = jdbc.update("""
                INSERT INTO clientes (sede_id, doc_type, numero, nombre, created_at, updated_at)
                SELECT DISTINCT ON (c.sede_id, c.cliente_tipo_doc, c.cliente_numero)
                       c.sede_id, c.cliente_tipo_doc, c.cliente_numero,
                       CASE WHEN c.cliente_nombre IS NULL OR c.cliente_nombre = ''
                                 OR upper(c.cliente_nombre) IN ('CLIENTES VARIOS', 'PÚBLICO GENERAL', 'PUBLICO GENERAL')
                            THEN ? ELSE c.cliente_nombre END,
                       now(), now()
                FROM comprobantes c
                WHERE c.sede_id IS NOT NULL
                  AND c.cliente_tipo_doc IN ('1', '4', '6', '7')
                  AND c.cliente_numero IS NOT NULL AND c.cliente_numero NOT IN ('-', '00000000')
                  AND NOT EXISTS (SELECT 1 FROM clientes k
                                  WHERE k.sede_id = c.sede_id AND k.doc_type = c.cliente_tipo_doc AND k.numero = c.cliente_numero)
                ORDER BY c.sede_id, c.cliente_tipo_doc, c.cliente_numero,
                         (CASE WHEN upper(coalesce(c.cliente_nombre, '')) IN ('', 'CLIENTES VARIOS', 'PÚBLICO GENERAL', 'PUBLICO GENERAL') THEN 1 ELSE 0 END),
                         c.created_at DESC
                """, ClienteService.SIN_NOMBRE);
        if (n > 0) {
            log.info("Clientes: {} registrado(s) a partir de ventas anteriores", n);
        }
    }
}
