package com.yisus.store_backend.sync.edge;

import com.yisus.store_backend.sync.SyncProtocol.CashRegisterOption;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Endpoints locales de la caja instalada (el backend solo escucha en 127.0.0.1).
 * La vinculación solo se puede hacer una vez, con la base local vacía.
 */
@RestController
@RequestMapping("/edge")
@Profile("edge")
@RequiredArgsConstructor
public class EdgeSyncController {

    private final EdgeSyncService sync;

    public record SetupCredentials(String cloudUrl, String email, String password) {}

    public record SetupRequest(String cloudUrl, String email, String password, Long cashRegisterId,
                               String deviceName, Boolean replace) {}

    @GetMapping("/status")
    public EdgeSyncService.Status status() {
        return sync.status();
    }

    @PostMapping("/setup/cash-registers")
    public List<CashRegisterOption> cashRegisters(@RequestBody SetupCredentials c) {
        return sync.cashRegisters(c.cloudUrl(), c.email(), c.password());
    }

    @PostMapping("/setup")
    public EdgeSyncService.Status setup(@RequestBody SetupRequest r) {
        sync.setup(r.cloudUrl(), r.email(), r.password(), r.cashRegisterId(), r.deviceName(),
                Boolean.TRUE.equals(r.replace()));
        return sync.status();
    }

    @PostMapping("/sync-now")
    public EdgeSyncService.Status syncNow() {
        sync.runCycle(true);
        return sync.status();
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> error(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", e.getMessage() == null ? e.toString() : e.getMessage()));
    }
}
