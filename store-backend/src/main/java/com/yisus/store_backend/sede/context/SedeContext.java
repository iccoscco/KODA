package com.yisus.store_backend.sede.context;

import com.yisus.store_backend.common.exception.ResourceNotFoundException;
import com.yisus.store_backend.sede.model.Sede;
import com.yisus.store_backend.sede.repository.SedeRepository;
import com.yisus.store_backend.user.model.User;
import com.yisus.store_backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Optional;

/**
 * Sede de la petición actual.
 * <ul>
 *   <li>Usuario con sede: siempre la suya (no puede ver otras).</li>
 *   <li>Superadmin: la elegida en el selector (cabecera {@value #HEADER}) o todas si no eligió.</li>
 * </ul>
 */
@Component("sedeContext")
@RequiredArgsConstructor
public class SedeContext {

    public static final String HEADER = "X-Sede-Id";
    public static final String SUPERADMIN_ROLE = "SUPERADMIN";
    private static final String USER_ATTR = "koda.currentUser";

    private final UserRepository userRepository;
    private final SedeRepository sedeRepository;

    /** Usuario autenticado (se busca una sola vez por petición). */
    public Optional<User> currentUser() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            Object cached = attrs.getAttribute(USER_ATTR, RequestAttributes.SCOPE_REQUEST);
            if (cached instanceof User u) return Optional.of(u);
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return Optional.empty();
        }
        Optional<User> user = userRepository.findByEmail(auth.getName());
        if (attrs != null) {
            user.ifPresent(u -> attrs.setAttribute(USER_ATTR, u, RequestAttributes.SCOPE_REQUEST));
        }
        return user;
    }

    public boolean isSuperAdmin() {
        return currentUser().map(SedeContext::isSuperAdmin).orElse(false);
    }

    public static boolean isSuperAdmin(User u) {
        return u.getRole() != null && SUPERADMIN_ROLE.equals(u.getRole().getName());
    }

    /** Sede de la petición, o null si es "todas las sedes" (superadmin sin selección). */
    public Long currentSedeId() {
        Long id = new SedeIdResolver().get();
        return id == SedeIdResolver.ALL ? null : id;
    }

    /**
     * Sede donde se registra una operación (venta, producto, caja...).
     * El superadmin debe haber elegido una sede en el selector.
     */
    public Sede requireSede() {
        Long id = currentSedeId();
        if (id == null) {
            throw new IllegalArgumentException(
                    "Selecciona una sede en la parte superior para realizar esta operación.");
        }
        return sedeRepository.findById(id)
                .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                .orElseThrow(() -> new IllegalArgumentException("La sede seleccionada no existe o está inactiva."));
    }

    /** Impide operar sobre un registro de otra sede (defensa adicional al filtro). */
    public void assertAccess(Sede sede) {
        Long current = currentSedeId();
        if (current != null && sede != null && !current.equals(sede.getId())) {
            throw new ResourceNotFoundException("Registro no encontrado en tu sede");
        }
    }
}
