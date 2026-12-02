package com.yisus.store_backend.sede.context;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.function.Supplier;

/**
 * Valor del parámetro del filtro de sede en cada consulta.
 * <ul>
 *   <li>Dentro de una petición HTTP: la sede que fijó {@link SedeInterceptor}
 *       (la del usuario o, si es superadmin, la elegida en el selector).</li>
 *   <li>Fuera de una petición (tareas programadas, envíos a SUNAT en segundo plano) o
 *       superadmin con "Todas las sedes": -1 = sin filtrar.</li>
 * </ul>
 */
public class SedeIdResolver implements Supplier<Long> {

    public static final long ALL = -1L;
    public static final String REQUEST_ATTR = "koda.sedeId";

    @Override
    public Long get() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return ALL;
        }
        Object v = attrs.getAttribute(REQUEST_ATTR, RequestAttributes.SCOPE_REQUEST);
        return v instanceof Long id ? id : ALL;
    }
}
