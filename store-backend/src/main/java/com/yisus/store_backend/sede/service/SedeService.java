package com.yisus.store_backend.sede.service;

import com.yisus.store_backend.cash.model.CashRegister;
import com.yisus.store_backend.cash.repository.CashRegisterRepository;
import com.yisus.store_backend.common.exception.DuplicateResourceException;
import com.yisus.store_backend.common.exception.ResourceNotFoundException;
import com.yisus.store_backend.sede.context.SedeContext;
import com.yisus.store_backend.sede.dto.SedeDTO;
import com.yisus.store_backend.sede.dto.SedeRequest;
import com.yisus.store_backend.sede.model.Sede;
import com.yisus.store_backend.sede.repository.SedeRepository;
import com.yisus.store_backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class SedeService {

    private final SedeRepository sedeRepository;
    private final CashRegisterRepository cashRegisterRepository;
    private final UserRepository userRepository;
    private final SedeContext sedeContext;
    private final com.yisus.store_backend.cash.service.CashRegisterSeriesService seriesService;

    /** Superadmin: todas las sedes. Resto: solo la suya. */
    @Transactional(readOnly = true)
    public List<SedeDTO> listVisibles() {
        if (sedeContext.isSuperAdmin()) {
            return sedeRepository.findAllByOrderByNombreAsc().stream().map(this::toDTO).toList();
        }
        return sedeContext.currentUser()
                .map(u -> u.getSede())
                .map(s -> List.of(toDTO(s)))
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public SedeDTO get(Long id) {
        return toDTO(find(id));
    }

    /** Crea la sede con su "Caja principal". */
    @Transactional
    public SedeDTO create(SedeRequest req) {
        SedeRequest r = normalize(req);
        validateUnique(r, null);
        Sede sede = sedeRepository.save(Sede.builder()
                .nombre(r.getNombre())
                .direccion(r.getDireccion())
                .telefono(r.getTelefono())
                .codigoEstablecimiento(r.getCodigoEstablecimiento())
                .isActive(true)
                .build());
        CashRegister caja = CashRegister.builder()
                .name("Caja principal")
                .balance(BigDecimal.ZERO)
                .sede(sede)
                .build();
        seriesService.assignNext(caja);
        cashRegisterRepository.save(caja);
        log.info("Sede creada: {} (id {})", sede.getNombre(), sede.getId());
        return toDTO(sede);
    }

    @Transactional
    public SedeDTO update(Long id, SedeRequest req) {
        Sede sede = find(id);
        SedeRequest r = normalize(req);
        validateUnique(r, id);
        sede.setNombre(r.getNombre());
        sede.setDireccion(r.getDireccion());
        sede.setTelefono(r.getTelefono());
        sede.setCodigoEstablecimiento(r.getCodigoEstablecimiento());
        return toDTO(sedeRepository.save(sede));
    }

    @Transactional
    public SedeDTO setActive(Long id, boolean active) {
        Sede sede = find(id);
        if (!active && Boolean.TRUE.equals(sede.getIsActive())
                && sedeRepository.findAllByIsActiveTrueOrderByNombreAsc().size() <= 1) {
            throw new IllegalArgumentException("Debe quedar al menos una sede activa.");
        }
        sede.setIsActive(active);
        return toDTO(sedeRepository.save(sede));
    }

    // ── Internos ─────────────────────────────────────────────────────────────

    private Sede find(Long id) {
        return sedeRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Sede no encontrada"));
    }

    private static SedeRequest normalize(SedeRequest r) {
        return SedeRequest.builder()
                .nombre(r.getNombre().trim())
                .direccion(blankToNull(r.getDireccion()))
                .telefono(blankToNull(r.getTelefono()))
                .codigoEstablecimiento(r.getCodigoEstablecimiento().trim())
                .build();
    }

    /** Nombre y código de establecimiento únicos (SUNAT: cada local tiene su propio código). */
    private void validateUnique(SedeRequest r, Long selfId) {
        sedeRepository.findByNombreIgnoreCase(r.getNombre()).ifPresent(s -> {
            if (!s.getId().equals(selfId)) throw new DuplicateResourceException("Ya existe una sede con ese nombre.");
        });
        for (Sede otra : sedeRepository.findAll()) {
            if (!otra.getId().equals(selfId) && r.getCodigoEstablecimiento().equals(otra.getCodigoEstablecimiento())) {
                throw new DuplicateResourceException("El código de establecimiento " + r.getCodigoEstablecimiento()
                        + " ya lo usa la sede " + otra.getNombre() + ".");
            }
        }
    }

    private SedeDTO toDTO(Sede s) {
        return SedeDTO.builder()
                .id(s.getId())
                .nombre(s.getNombre())
                .direccion(s.getDireccion())
                .telefono(s.getTelefono())
                .codigoEstablecimiento(s.getCodigoEstablecimiento())
                .cajas(sedeRepository.countCajas(s.getId()))
                .isActive(s.getIsActive())
                .usuarios(userRepository.countBySede_IdAndIsActiveTrue(s.getId()))
                .createdAt(s.getCreatedAt())
                .build();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
