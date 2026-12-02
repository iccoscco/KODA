package com.yisus.store_backend.peruapi;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Buscador de clientes por DNI/RUC para la pantalla de venta (PeruAPI). */
@RestController
@RequestMapping("/clientes")
@RequiredArgsConstructor
@Tag(name = "Clientes", description = "Consulta de DNI y RUC (PeruAPI)")
@SecurityRequirement(name = "Bearer Authentication")
public class ClientLookupController {

    private final PeruApiService peruApiService;
    private final PeruApiProperties props;

    @GetMapping("/dni/{dni}")
    @PreAuthorize("hasAuthority('orders.create')")
    @Operation(summary = "Buscar persona por DNI",
            description = "Primero en ventas anteriores; si no está y soloLocal=false, en PeruAPI.")
    public ResponseEntity<ClientLookupDTO> dni(@PathVariable String dni,
                                               @RequestParam(defaultValue = "false") boolean soloLocal) {
        return ResponseEntity.ok(safe(() -> peruApiService.buscarDni(dni, soloLocal), "1", dni));
    }

    @GetMapping("/ruc/{ruc}")
    @PreAuthorize("hasAuthority('orders.create')")
    @Operation(summary = "Buscar empresa por RUC",
            description = "Primero en ventas anteriores; si no está y soloLocal=false, en PeruAPI.")
    public ResponseEntity<ClientLookupDTO> ruc(@PathVariable String ruc,
                                               @RequestParam(defaultValue = "false") boolean soloLocal) {
        return ResponseEntity.ok(safe(() -> peruApiService.buscarRuc(ruc, soloLocal), "6", ruc));
    }

    @GetMapping("/buscar/{docType}/{numero}")
    @PreAuthorize("hasAuthority('orders.create')")
    @Operation(summary = "Buscar cliente por cualquier documento (DNI, C.E., pasaporte o RUC)",
            description = "Primero clientes registrados de la sede; DNI y RUC además en PeruAPI (si soloLocal=false).")
    public ResponseEntity<ClientLookupDTO> buscar(@PathVariable String docType, @PathVariable String numero,
                                                  @RequestParam(defaultValue = "false") boolean soloLocal) {
        return ResponseEntity.ok(safe(() -> peruApiService.buscarDocumento(docType, numero, soloLocal), docType, numero));
    }

    @GetMapping("/consulta-config")
    @PreAuthorize("hasAuthority('orders.create')")
    @Operation(summary = "Indica si la consulta en línea (PeruAPI) está configurada")
    public ResponseEntity<Map<String, Boolean>> config() {
        return ResponseEntity.ok(Map.of("enLinea", props.isConfigured()));
    }

    /** Un fallo de PeruAPI no debe impedir vender: se informa y se escribe el nombre a mano. */
    private ClientLookupDTO safe(java.util.function.Supplier<ClientLookupDTO> call, String docType, String numero) {
        try {
            return call.get();
        } catch (PeruApiService.PeruApiException e) {
            return ClientLookupDTO.builder().ok(false).docType(docType).numero(numero).message(e.getMessage()).build();
        }
    }
}
