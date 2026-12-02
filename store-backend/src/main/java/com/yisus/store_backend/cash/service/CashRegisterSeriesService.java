package com.yisus.store_backend.cash.service;

import com.yisus.store_backend.cash.model.CashRegister;
import com.yisus.store_backend.cash.repository.CashRegisterRepository;
import com.yisus.store_backend.common.exception.DuplicateResourceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Series SUNAT por caja (punto de emisión): cada caja tiene su serie de boleta, factura y recibo,
 * y ninguna se repite en todo el sistema (todas las sedes comparten el mismo RUC).
 */
@Service
@RequiredArgsConstructor
public class CashRegisterSeriesService {

    private final CashRegisterRepository cashRegisterRepository;

    /** Asigna a la caja las siguientes series libres (B00n / F00n / R00n con el mismo n). */
    public void assignNext(CashRegister register) {
        Set<String> used = usedSeries(register.getId());
        for (int n = 1; n < 1000; n++) {
            String num = String.format("%03d", n);
            String b = "B" + num, f = "F" + num, r = "R" + num;
            if (!used.contains(b) && !used.contains(f) && !used.contains(r)) {
                register.setSerieBoleta(b);
                register.setSerieFactura(f);
                register.setSerieRecibo(r);
                return;
            }
        }
        throw new IllegalStateException("No quedan series libres.");
    }

    /** Aplica series indicadas por el usuario (validadas) o, si no se indicó ninguna, las siguientes libres. */
    public void apply(CashRegister register, String boleta, String factura, String recibo) {
        boolean any = notBlank(boleta) || notBlank(factura) || notBlank(recibo);
        if (!any) {
            if (register.getSerieBoleta() == null) assignNext(register);
            return;
        }
        if (!notBlank(boleta) || !notBlank(factura) || !notBlank(recibo)) {
            throw new IllegalArgumentException("Indica las tres series de la caja (boleta, factura y recibo).");
        }
        String b = boleta.trim().toUpperCase(Locale.ROOT);
        String f = factura.trim().toUpperCase(Locale.ROOT);
        String r = recibo.trim().toUpperCase(Locale.ROOT);
        if (Set.of(b, f, r).size() < 3) {
            throw new IllegalArgumentException("Las tres series de la caja deben ser distintas.");
        }
        Set<String> used = usedSeries(register.getId());
        for (String s : List.of(b, f, r)) {
            if (used.contains(s)) {
                throw new DuplicateResourceException("La serie " + s + " ya la usa otra caja.");
            }
        }
        register.setSerieBoleta(b);
        register.setSerieFactura(f);
        register.setSerieRecibo(r);
    }

    /** Series usadas por las demás cajas (de todas las sedes). */
    private Set<String> usedSeries(Long selfId) {
        Set<String> used = new HashSet<>();
        for (Object[] row : cashRegisterRepository.findAllSeriesRaw()) {
            Long id = row[0] == null ? null : ((Number) row[0]).longValue();
            if (selfId != null && Objects.equals(id, selfId)) continue;
            for (int i = 1; i <= 3; i++) {
                if (row[i] != null) used.add(row[i].toString());
            }
        }
        return used;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
