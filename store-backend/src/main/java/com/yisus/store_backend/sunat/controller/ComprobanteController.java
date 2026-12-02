package com.yisus.store_backend.sunat.controller;

import com.yisus.store_backend.sunat.dto.ComprobanteDTO;
import com.yisus.store_backend.sunat.dto.PendingDayDTO;
import com.yisus.store_backend.sunat.dto.SunatEnvioDTO;
import com.yisus.store_backend.sunat.model.SunatEnvio;
import com.yisus.store_backend.sunat.repository.SunatEnvioRepository;
import com.yisus.store_backend.sunat.model.Comprobante;
import com.yisus.store_backend.sunat.model.ComprobanteStatus;
import com.yisus.store_backend.sunat.model.DocumentType;
import com.yisus.store_backend.sunat.repository.ComprobanteRepository;
import com.yisus.store_backend.sunat.service.ComprobanteService;
import com.yisus.store_backend.sunat.service.SunatEmissionService;
import com.yisus.store_backend.sunat.service.SunatFileStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/comprobantes")
@RequiredArgsConstructor
@Tag(name = "Comprobantes", description = "Comprobantes electrónicos (SUNAT beta)")
@SecurityRequirement(name = "Bearer Authentication")
public class ComprobanteController {

    private final ComprobanteRepository comprobanteRepository;
    private final SunatEnvioRepository envioRepository;
    private final com.yisus.store_backend.sede.context.SedeContext sedeContext;
    private final ComprobanteService comprobanteService;
    private final SunatEmissionService emission;
    private final SunatFileStore files;

    @GetMapping
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Listar comprobantes (más recientes primero)")
    public ResponseEntity<List<ComprobanteDTO>> list(@RequestParam(required = false) DocumentType tipo,
                                                     @RequestParam(required = false) ComprobanteStatus estado,
                                                     @RequestParam(defaultValue = "200") int limit) {
        return ResponseEntity.ok(comprobanteService.list(tipo, estado, Math.min(limit, 500)));
    }

    @GetMapping("/pendientes")
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Cantidad de comprobantes pendientes de envío o respuesta")
    public ResponseEntity<Map<String, Long>> pendientes() {
        return ResponseEntity.ok(comprobanteService.pendingCounts());
    }

    @GetMapping("/order/{orderId}")
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Comprobante de una venta")
    public ResponseEntity<ComprobanteDTO> byOrder(@PathVariable Long orderId) {
        return comprobanteService.findByOrderId(orderId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/emitir")
    @PreAuthorize("hasAuthority('orders.update')")
    @Operation(summary = "Reintentar el envío de una factura a SUNAT")
    public ResponseEntity<ComprobanteDTO> emitir(@PathVariable Long id) {
        Comprobante c = comprobanteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Comprobante no encontrado"));
        if (c.getTipoDoc() != DocumentType.FACTURA) {
            throw new IllegalArgumentException("Solo las facturas se envían de forma individual; las boletas van en el resumen diario.");
        }
        emission.emitirFactura(id);
        return ResponseEntity.ok(comprobanteService.findByOrderId(c.getOrder().getId()).orElseThrow());
    }

    @PostMapping("/resumen-diario")
    @PreAuthorize("hasAuthority('orders.update')")
    @Operation(summary = "Enviar el resumen diario de boletas",
            description = "Con 'fecha' envía las boletas pendientes de ese día (hasta 100, como jyza; "
                    + "bloqueado si hay una fecha anterior pendiente). Sin 'fecha' envía todas, de la más antigua a la más reciente.")
    public ResponseEntity<Map<String, Object>> resumenDiario(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId) {
        // Usuario de sede: siempre la suya. Superadmin: la indicada (o la del selector).
        Long sede = sedeContext.currentSedeId() != null ? sedeContext.currentSedeId() : sedeId;
        if (sede == null) {
            throw new IllegalArgumentException("Indica la sede del resumen (elige una sede en la parte superior).");
        }
        List<SunatEmissionService.ResumenResult> resultados = fecha != null
                ? List.of(emission.enviarResumenFecha(fecha, sede))
                : emission.enviarResumenDiario(1, 0);
        int enviadas = resultados.stream()
                .filter(r -> "ACEPTADO".equals(r.estado()) || "ENVIADO".equals(r.estado()))
                .mapToInt(SunatEmissionService.ResumenResult::cantidad).sum();
        SunatEmissionService.ResumenResult ultimo = resultados.get(resultados.size() - 1);
        Map<String, Object> body = new HashMap<>();
        body.put("boletasEnviadas", enviadas);
        body.put("estado", ultimo.estado());
        body.put("mensaje", ultimo.mensaje());
        body.put("envioId", ultimo.envioId());
        return ResponseEntity.ok(body);
    }

    @GetMapping("/resumen-diario/pendientes")
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Boletas pendientes de resumen agrupadas por fecha (vista previa)")
    public ResponseEntity<List<PendingDayDTO>> pendientesPorFecha() {
        return ResponseEntity.ok(comprobanteService.pendientesPorFecha());
    }

    @GetMapping("/resumenes")
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Resúmenes diarios y bajas enviados a SUNAT (más recientes primero)")
    public ResponseEntity<List<SunatEnvioDTO>> resumenes() {
        return ResponseEntity.ok(comprobanteService.listEnvios());
    }

    @GetMapping("/resumenes/{id}")
    @PreAuthorize("hasAuthority('orders.read')")
    @Operation(summary = "Detalle de un resumen con sus comprobantes incluidos")
    public ResponseEntity<SunatEnvioDTO> resumen(@PathVariable Long id) {
        return ResponseEntity.ok(comprobanteService.getEnvio(id));
    }

    @PostMapping("/resumenes/{id}/consultar")
    @PreAuthorize("hasAuthority('orders.update')")
    @Operation(summary = "Consultar el CDR de un resumen en SUNAT")
    public ResponseEntity<Map<String, Object>> consultarResumen(@PathVariable Long id) {
        SunatEmissionService.ResumenResult r = emission.consultarResumen(id);
        Map<String, Object> body = new HashMap<>();
        body.put("estado", r.estado());
        body.put("mensaje", r.mensaje());
        body.put("resumen", comprobanteService.getEnvio(id));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/resumenes/{id}/xml")
    @PreAuthorize("hasAuthority('orders.read')")
    public ResponseEntity<Resource> resumenXml(@PathVariable Long id) {
        SunatEnvio e = envioRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Resumen no encontrado"));
        return download(e.getXmlPath(), MediaType.APPLICATION_XML);
    }

    @GetMapping("/resumenes/{id}/cdr")
    @PreAuthorize("hasAuthority('orders.read')")
    public ResponseEntity<Resource> resumenCdr(@PathVariable Long id) {
        SunatEnvio e = envioRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Resumen no encontrado"));
        return download(e.getCdrPath(), MediaType.parseMediaType("application/zip"));
    }

    @PostMapping("/consultar-envios")
    @PreAuthorize("hasAuthority('orders.update')")
    @Operation(summary = "Consultar a SUNAT los tickets pendientes (resúmenes y bajas)")
    public ResponseEntity<Map<String, String>> consultar() {
        emission.consultarEnvios();
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @GetMapping("/{id}/xml")
    @PreAuthorize("hasAuthority('orders.read')")
    public ResponseEntity<Resource> xml(@PathVariable Long id) {
        Comprobante c = comprobanteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Comprobante no encontrado"));
        return download(c.getXmlPath(), MediaType.APPLICATION_XML);
    }

    @GetMapping("/{id}/cdr")
    @PreAuthorize("hasAuthority('orders.read')")
    public ResponseEntity<Resource> cdr(@PathVariable Long id) {
        Comprobante c = comprobanteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Comprobante no encontrado"));
        return download(c.getCdrPath(), MediaType.parseMediaType("application/zip"));
    }

    private ResponseEntity<Resource> download(String relativePath, MediaType type) {
        if (relativePath == null) {
            return ResponseEntity.notFound().build();
        }
        Path p = files.resolve(relativePath);
        if (!Files.isRegularFile(p)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + p.getFileName() + "\"")
                .body(new FileSystemResource(p));
    }
}
