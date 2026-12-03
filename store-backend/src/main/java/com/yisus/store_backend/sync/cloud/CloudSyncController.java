package com.yisus.store_backend.sync.cloud;

import com.yisus.store_backend.sync.SyncProtocol;
import com.yisus.store_backend.sync.SyncProtocol.CashRegisterOption;
import com.yisus.store_backend.sync.SyncProtocol.Credentials;
import com.yisus.store_backend.sync.SyncProtocol.PullResponse;
import com.yisus.store_backend.sync.SyncProtocol.PushRequest;
import com.yisus.store_backend.sync.SyncProtocol.PushResponse;
import com.yisus.store_backend.sync.SyncProtocol.RegisterRequest;
import com.yisus.store_backend.sync.SyncProtocol.RegisterResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Endpoints que usan las cajas instaladas. Públicos a nivel de Spring Security:
 * la vinculación pide credenciales de administrador y el resto el token de la caja.
 */
@RestController
@RequestMapping("/sync")
@Profile("!edge")
@RequiredArgsConstructor
public class CloudSyncController {

    private final CloudSyncService service;

    @PostMapping("/cash-registers")
    public List<CashRegisterOption> cashRegisters(@RequestBody Credentials c) {
        return service.cashRegistersFor(c.email(), c.password());
    }

    @PostMapping("/register")
    public RegisterResponse register(@RequestBody RegisterRequest req) {
        return service.register(req);
    }

    @PostMapping("/push")
    public PushResponse push(@RequestHeader(SyncProtocol.HEADER_NODE) Long nodeId,
                             @RequestHeader(SyncProtocol.HEADER_TOKEN) String token,
                             @RequestBody PushRequest req) {
        SyncNode node = service.authenticateNode(nodeId, token);
        return service.applyEvents(node, req.events() == null ? List.of() : req.events());
    }

    @GetMapping("/pull")
    public PullResponse pull(@RequestHeader(SyncProtocol.HEADER_NODE) Long nodeId,
                             @RequestHeader(SyncProtocol.HEADER_TOKEN) String token) {
        return service.snapshot(service.authenticateNode(nodeId, token));
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, String>> forbidden(SecurityException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<Map<String, String>> badRequest(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }
}
