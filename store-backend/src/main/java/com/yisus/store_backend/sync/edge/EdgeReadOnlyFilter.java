package com.yisus.store_backend.sync.edge;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * En la caja instalada, los datos que manda la nube (catálogo, usuarios, roles, sedes,
 * configuración, cajas) son de solo lectura: se editan en la web y llegan por sincronización.
 * Tampoco se hacen envíos manuales a SUNAT (los hace la nube).
 */
@Component
@Profile("edge")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EdgeReadOnlyFilter extends OncePerRequestFilter {

    private static final List<String> CLOUD_OWNED = List.of(
            "/products", "/categories", "/users", "/roles", "/sedes", "/store-config",
            "/cash/registers", "/cash/outflow-reasons", "/comprobantes", "/auth/register");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String method = request.getMethod();
        boolean write = !("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method));
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (write && CLOUD_OWNED.stream().anyMatch(p -> path.equals(p) || path.startsWith(p + "/"))) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            response.setContentType("application/json");
            response.getOutputStream().write(
                    "{\"message\":\"En la caja instalada esto es de solo lectura: hazlo desde el sistema web y llegará al sincronizar.\"}"
                            .getBytes(StandardCharsets.UTF_8));
            return;
        }
        chain.doFilter(request, response);
    }
}
