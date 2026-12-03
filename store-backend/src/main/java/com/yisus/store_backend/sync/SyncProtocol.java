package com.yisus.store_backend.sync;

import java.util.List;
import java.util.Map;

/** Mensajes entre la caja instalada y la nube (JSON). */
public final class SyncProtocol {

    private SyncProtocol() {}

    public static final String HEADER_NODE = "X-Koda-Node";
    public static final String HEADER_TOKEN = "X-Koda-Token";

    /** Credenciales de un administrador para vincular la caja. */
    public record Credentials(String email, String password) {}

    public record CashRegisterOption(Long id, String name, Long sedeId, String sedeNombre, boolean vinculada) {}

    public record RegisterRequest(String email, String password, Long cashRegisterId,
                                  String deviceName, boolean replace) {}

    public record RegisterResponse(Long nodeId, String token, Long sedeId, Long cashRegisterId, long idBase) {}

    /**
     * Un cambio de la caja. op = "U" (insertar/actualizar con la fila completa) o "D" (borrar).
     */
    public record Event(String table, String op, Long id, Map<String, Object> row) {}

    public record PushRequest(List<Event> events) {}

    /**
     * applied = cuántos eventos (desde el inicio) quedaron aplicados en la nube.
     * Si applied &lt; events.size(), error explica por qué se detuvo en ese evento.
     */
    public record PushResponse(int applied, String error) {}

    /** Foto de los datos de la nube que necesita la caja. tables: tabla → filas. */
    public record PullResponse(String serverTime, Map<String, List<Map<String, Object>>> tables) {}
}
