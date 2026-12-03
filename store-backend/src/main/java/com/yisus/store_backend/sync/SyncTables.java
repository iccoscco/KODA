package com.yisus.store_backend.sync;

import java.util.List;
import java.util.Set;

/**
 * Qué tablas sincroniza la caja instalada (nodo "edge") y quién es dueño de cada una.
 *
 * <ul>
 *   <li><b>De la caja</b> (push caja → nube): lo que se genera al vender y operar la caja.
 *       La caja usa su propio rango de IDs ({@link #idBase(long)}), así que el mismo ID
 *       vale en la caja y en la nube y las relaciones entre filas no se rompen.</li>
 *   <li><b>De la nube</b> (pull nube → caja): catálogo, usuarios, roles, cajas y configuración.
 *       La caja los guarda con el mismo ID que en la nube.</li>
 * </ul>
 */
public final class SyncTables {

    private SyncTables() {}

    /** Tamaño del rango de IDs de cada caja instalada: nodo N usa [N·10^12, (N+1)·10^12). */
    public static final long ID_RANGE = 1_000_000_000_000L;

    public static long idBase(long nodeId) {
        return nodeId * ID_RANGE;
    }

    /**
     * Tablas que genera la caja, en orden de dependencias (padres antes que hijos).
     * El orden real de envío es el de la bandeja de salida; esta lista define qué se vigila.
     */
    public static final List<String> EDGE_OWNED = List.of(
            "clientes",
            "comprobante_series",
            "cash_openings",
            "orders",
            "order_items",
            "payments",
            "shipping_addresses",
            "comprobantes",
            "cash_inflows",
            "cash_outflows",
            "stock_movements");

    /**
     * Tablas de la nube de las que la caja informa UN campo: el saldo de su propia caja
     * (cada venta lo mueve). Solo se vigilan las actualizaciones.
     */
    public static final List<String> EDGE_UPDATES_ONLY = List.of("cash_register");

    /** Tablas sin columna id propia o que se emparejan por clave natural. */
    public static final Set<String> NATURAL_KEY = Set.of("clientes", "comprobante_series");

    /** Columnas de comprobantes que solo escribe la nube (resultado de SUNAT). */
    public static final List<String> COMPROBANTE_SUNAT_FIELDS = List.of(
            "estado", "codigo_sunat", "descripcion_sunat", "enviado_sunat_at",
            "hash_xml", "xml_path", "cdr_path", "updated_at");

    /** Tablas que la caja baja de la nube (en este orden). */
    public static final List<String> PULLED = List.of(
            "sedes",
            "roles",
            "permissions",
            "role_permissions",
            "users",
            "categories",
            "products",
            "product_images",
            "cash_register",
            "outflow_reasons",
            "store_config",
            "clientes",
            "comprobante_series",
            "comprobantes");
}
