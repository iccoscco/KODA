package com.yisus.store_backend.sede.context;

import com.yisus.store_backend.sede.repository.SedeRepository;
import com.yisus.store_backend.user.model.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * Fija la sede de cada petición (atributo leído por {@link SedeIdResolver}):
 * la del usuario, o para el superadmin la de la cabecera X-Sede-Id (sin cabecera = todas).
 * Un usuario sin sede que no es superadmin no ve datos de ninguna sede.
 */
@Component
@RequiredArgsConstructor
public class SedeInterceptor implements HandlerInterceptor {

    /** Sede inexistente: no coincide con ningún registro. */
    private static final long NONE = 0L;

    private final SedeContext sedeContext;
    private final SedeRepository sedeRepository;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Optional<User> user = sedeContext.currentUser();
        if (user.isEmpty()) {
            return true; // endpoints públicos (login, etc.)
        }
        User u = user.get();
        Long sedeId;
        if (SedeContext.isSuperAdmin(u)) {
            sedeId = parseHeader(request.getHeader(SedeContext.HEADER));
        } else if (u.getSede() != null) {
            sedeId = u.getSede().getId();
        } else {
            sedeId = NONE;
        }
        if (sedeId != null) {
            request.setAttribute(SedeIdResolver.REQUEST_ATTR, sedeId);
        }
        return true;
    }

    /** Sede elegida por el superadmin; inválida o inexistente = todas. */
    private Long parseHeader(String value) {
        if (value == null || value.isBlank() || "all".equalsIgnoreCase(value.trim())) {
            return null;
        }
        try {
            long id = Long.parseLong(value.trim());
            return sedeRepository.existsById(id) ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
