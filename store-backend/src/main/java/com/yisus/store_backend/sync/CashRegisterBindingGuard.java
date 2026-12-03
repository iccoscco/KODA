package com.yisus.store_backend.sync;

import com.yisus.store_backend.sync.cloud.SyncNodeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Una caja vinculada a una app instalada es de esa app: sus series (correlativos) y su saldo
 * solo los mueve ella. En la nube se impide vender o abrir/cerrar esa caja desde la web.
 */
@Component
public class CashRegisterBindingGuard {

    private final SyncNodeRepository nodes;
    private final boolean edge;

    public CashRegisterBindingGuard(SyncNodeRepository nodes,
                                    @Value("${app.node-role:cloud}") String nodeRole) {
        this.nodes = nodes;
        this.edge = "edge".equalsIgnoreCase(nodeRole);
    }

    public void assertWebMayOperate(Long cashRegisterId) {
        if (edge || cashRegisterId == null) {
            return;
        }
        if (nodes.existsByCashRegisterIdAndIsActiveTrue(cashRegisterId)) {
            throw new IllegalArgumentException(
                    "Esta caja trabaja con la app instalada en la tienda: opérala desde ese equipo.");
        }
    }
}
