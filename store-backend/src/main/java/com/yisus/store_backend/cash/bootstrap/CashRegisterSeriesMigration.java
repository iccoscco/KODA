package com.yisus.store_backend.cash.bootstrap;

import com.yisus.store_backend.cash.model.CashRegister;
import com.yisus.store_backend.cash.repository.CashRegisterRepository;
import com.yisus.store_backend.cash.service.CashRegisterSeriesService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Series por caja (idempotente; corre después de {@link CashRegisterBootstrap}):
 * <ol>
 *   <li>Si las sedes aún tienen series (versión anterior), la primera caja de cada sede hereda
 *       las de su sede, para no cambiar la numeración que ya se usaba.</li>
 *   <li>Las cajas sin series reciben las siguientes libres.</li>
 *   <li>Se eliminan las columnas de series de la tabla de sedes.</li>
 * </ol>
 */
@Component
// En la caja instalada (perfil edge) los datos maestros llegan de la nube por sincronización.
@org.springframework.context.annotation.Profile("!edge")
@Order(11)
@RequiredArgsConstructor
@Slf4j
public class CashRegisterSeriesMigration implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final CashRegisterRepository cashRegisterRepository;
    private final CashRegisterSeriesService seriesService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean sedesConSeries = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM information_schema.columns
                               WHERE table_name = 'sedes' AND column_name = 'serie_boleta')
                """, Boolean.class));

        if (sedesConSeries) {
            Set<String> usadas = new HashSet<>();
            for (Map<String, Object> r : jdbc.queryForList(
                    "SELECT serie_boleta, serie_factura, serie_recibo FROM cash_register WHERE serie_boleta IS NOT NULL")) {
                r.values().forEach(v -> { if (v != null) usadas.add(v.toString()); });
            }
            for (Map<String, Object> sede : jdbc.queryForList(
                    "SELECT id, serie_boleta, serie_factura, serie_recibo FROM sedes ORDER BY id")) {
                String b = (String) sede.get("serie_boleta");
                String f = (String) sede.get("serie_factura");
                String rc = (String) sede.get("serie_recibo");
                if (b == null || f == null || rc == null || usadas.contains(b) || usadas.contains(f) || usadas.contains(rc)) {
                    continue;
                }
                List<Long> primera = jdbc.queryForList(
                        "SELECT id FROM cash_register WHERE sede_id = ? AND serie_boleta IS NULL ORDER BY id LIMIT 1",
                        Long.class, ((Number) sede.get("id")).longValue());
                if (!primera.isEmpty()) {
                    jdbc.update("UPDATE cash_register SET serie_boleta = ?, serie_factura = ?, serie_recibo = ? WHERE id = ?",
                            b, f, rc, primera.get(0));
                    usadas.addAll(List.of(b, f, rc));
                    log.info("Series {}/{}/{} pasan de la sede {} a su caja {}", b, f, rc, sede.get("id"), primera.get(0));
                }
            }
        }

        for (CashRegister caja : cashRegisterRepository.findAllByOrderByIdAsc()) {
            if (caja.getSerieBoleta() == null || caja.getSerieFactura() == null || caja.getSerieRecibo() == null) {
                caja.setSerieBoleta(null);
                caja.setSerieFactura(null);
                caja.setSerieRecibo(null);
                seriesService.assignNext(caja);
                cashRegisterRepository.saveAndFlush(caja);
                log.info("Caja {} ({}) recibe las series {}/{}/{}", caja.getId(), caja.getName(),
                        caja.getSerieBoleta(), caja.getSerieFactura(), caja.getSerieRecibo());
            }
        }

        if (sedesConSeries) {
            jdbc.execute("ALTER TABLE sedes DROP COLUMN IF EXISTS serie_boleta");
            jdbc.execute("ALTER TABLE sedes DROP COLUMN IF EXISTS serie_factura");
            jdbc.execute("ALTER TABLE sedes DROP COLUMN IF EXISTS serie_recibo");
            log.info("Series movidas de las sedes a las cajas");
        }
    }
}
