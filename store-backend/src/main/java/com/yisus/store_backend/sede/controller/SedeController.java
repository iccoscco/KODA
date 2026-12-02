package com.yisus.store_backend.sede.controller;

import com.yisus.store_backend.sede.dto.SedeDTO;
import com.yisus.store_backend.sede.dto.SedeRequest;
import com.yisus.store_backend.sede.service.SedeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Sedes. Listar: cualquier usuario (ve la suya; el superadmin todas). Administrar: solo SUPERADMIN. */
@RestController
@RequestMapping("/sedes")
@RequiredArgsConstructor
@Tag(name = "Sedes", description = "Multisede")
@SecurityRequirement(name = "Bearer Authentication")
public class SedeController {

    private final SedeService sedeService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Sedes visibles para el usuario actual")
    public ResponseEntity<List<SedeDTO>> list() {
        return ResponseEntity.ok(sedeService.listVisibles());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@sedeContext.isSuperAdmin()")
    public ResponseEntity<SedeDTO> get(@PathVariable Long id) {
        return ResponseEntity.ok(sedeService.get(id));
    }

    @PostMapping
    @PreAuthorize("@sedeContext.isSuperAdmin()")
    @Operation(summary = "Crear sede (crea también su Caja principal)")
    public ResponseEntity<SedeDTO> create(@Valid @RequestBody SedeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sedeService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@sedeContext.isSuperAdmin()")
    public ResponseEntity<SedeDTO> update(@PathVariable Long id, @Valid @RequestBody SedeRequest request) {
        return ResponseEntity.ok(sedeService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("@sedeContext.isSuperAdmin()")
    public ResponseEntity<SedeDTO> status(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        return ResponseEntity.ok(sedeService.setActive(id, Boolean.TRUE.equals(body.get("isActive"))));
    }
}
