package com.yisus.store_backend.cliente;

import com.yisus.store_backend.cliente.dto.ClienteDTO;
import com.yisus.store_backend.cliente.dto.ClienteHistorialDTO;
import com.yisus.store_backend.cliente.dto.ClienteRequest;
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

/** Panel de clientes: registrados por sede, con datos de contacto e historial de compras. */
@RestController
@RequestMapping("/clientes")
@RequiredArgsConstructor
@Tag(name = "Clientes", description = "Clientes registrados e historial de compras")
@SecurityRequirement(name = "Bearer Authentication")
public class ClienteController {

    private final ClienteService service;

    @GetMapping
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Clientes registrados (búsqueda por nombre, documento, correo o teléfono)")
    public ResponseEntity<List<ClienteDTO>> listar(@RequestParam(required = false) String search,
                                                   @RequestParam(defaultValue = "200") int limit) {
        return ResponseEntity.ok(service.listar(search, limit));
    }

    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasAuthority('orders.read')")
    public ResponseEntity<ClienteDTO> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('orders.create')")
    @Operation(summary = "Registrar un cliente a mano")
    public ResponseEntity<ClienteDTO> crear(@Valid @RequestBody ClienteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(request));
    }

    @PutMapping("/{id:\\d+}")
    @PreAuthorize("hasAuthority('orders.create')")
    @Operation(summary = "Editar nombre y datos de contacto (el documento no cambia)")
    public ResponseEntity<ClienteDTO> actualizar(@PathVariable Long id, @Valid @RequestBody ClienteRequest request) {
        return ResponseEntity.ok(service.actualizar(id, request));
    }

    @GetMapping("/{id:\\d+}/historial")
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Historial: comprobantes, detalle de compras y productos más comprados")
    public ResponseEntity<ClienteHistorialDTO> historial(@PathVariable Long id) {
        return ResponseEntity.ok(service.historial(id));
    }
}
