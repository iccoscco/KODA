package com.yisus.store_backend.peruapi;

import com.yisus.store_backend.cliente.ClienteService;
import com.yisus.store_backend.cliente.DocumentoIdentidad;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.Optional;

/**
 * Búsqueda de clientes por DNI/RUC, igual que en jyza:
 * 1) primero en ventas anteriores (no gasta consultas de la API);
 * 2) si no está y se permite, en PeruAPI ({base}/dni/{n} y {base}/ruc/{n} con cabecera X-API-KEY).
 */
@Service
@Slf4j
public class PeruApiService {

    private final PeruApiProperties props;
    private final ClienteService clienteService;

    public PeruApiService(PeruApiProperties props, ClienteService clienteService) {
        this.props = props;
        this.clienteService = clienteService;
    }

    /**
     * Carnet de extranjería (4) y pasaporte (7): no hay consulta en línea, solo clientes registrados.
     */
    @Transactional(readOnly = true)
    public ClientLookupDTO buscarDocumento(String docType, String numero, boolean soloLocal) {
        String n = DocumentoIdentidad.normalizar(numero);
        switch (docType == null ? "" : docType) {
            case "1": return buscarDni(n, soloLocal);
            case "6": return buscarRuc(n, soloLocal);
            case "4":
            case "7":
                try {
                    DocumentoIdentidad.validar(docType, n);
                } catch (IllegalArgumentException e) {
                    return error(docType, n, e.getMessage());
                }
                return buscarLocal(docType, n).orElseGet(() -> ClientLookupDTO.builder()
                        .ok(false).local(true).docType(docType).numero(n)
                        .message(soloLocal ? "No registrado"
                                : "Cliente no registrado. Escribe el nombre: se registrará al vender.")
                        .build());
            default: return error(docType, n, "Tipo de documento no válido.");
        }
    }

    @Transactional(readOnly = true)
    public ClientLookupDTO buscarDni(String dni, boolean soloLocal) {
        if (dni == null || !dni.matches("\\d{8}")) {
            return error("1", dni, "DNI inválido: debe tener 8 dígitos.");
        }
        if (!"00000000".equals(dni)) {
            Optional<ClientLookupDTO> local = buscarLocal("1", dni);
            if (local.isPresent()) return local.get();
        }
        if (soloLocal) {
            return ClientLookupDTO.builder().ok(false).local(true).docType("1").numero(dni).message("No registrado").build();
        }

        Map<String, Object> json = consultar("/dni/" + dni);
        if (json == null) {
            return noConfigurada("1", dni);
        }
        String nombre = text(json.get("cliente"));
        if (nombre.isEmpty()) {
            nombre = (text(json.get("nombres")) + " " + text(json.get("apellido_paterno")) + " "
                    + text(json.get("apellido_materno"))).trim().replaceAll("\\s+", " ");
        }
        if (nombre.isEmpty()) {
            return error("1", dni, "No se encontró el DNI " + dni + ".");
        }
        return ClientLookupDTO.builder()
                .ok(true).docType("1")
                .numero(text(json.get("dni")).isEmpty() ? dni : text(json.get("dni")))
                .nombre(nombre)
                .build();
    }

    @Transactional(readOnly = true)
    public ClientLookupDTO buscarRuc(String ruc, boolean soloLocal) {
        if (ruc == null || !ruc.matches("\\d{11}")) {
            return error("6", ruc, "RUC inválido: debe tener 11 dígitos.");
        }
        Optional<ClientLookupDTO> local = buscarLocal("6", ruc);
        if (local.isPresent()) return local.get();
        if (soloLocal) {
            return ClientLookupDTO.builder().ok(false).local(true).docType("6").numero(ruc).message("No registrado").build();
        }

        Map<String, Object> json = consultar("/ruc/" + ruc);
        if (json == null) {
            return noConfigurada("6", ruc);
        }
        String razonSocial = text(json.get("razon_social"));
        if (razonSocial.isEmpty()) {
            return error("6", ruc, "No se encontró el RUC " + ruc + ".");
        }
        String estado = text(json.get("estado"));
        String condicion = text(json.get("condicion"));
        String aviso = null;
        if ((!estado.isEmpty() && !estado.equalsIgnoreCase("ACTIVO"))
                || (!condicion.isEmpty() && !condicion.equalsIgnoreCase("HABIDO"))) {
            aviso = "Atención: el RUC figura como " + estado + " / " + condicion + ".";
        }
        return ClientLookupDTO.builder()
                .ok(true).docType("6")
                .numero(text(json.get("ruc")).isEmpty() ? ruc : text(json.get("ruc")))
                .nombre(razonSocial)
                .direccion(emptyToNull(text(json.get("direccion"))))
                .estado(emptyToNull(estado))
                .condicion(emptyToNull(condicion))
                .message(aviso)
                .build();
    }

    // ── Internos ─────────────────────────────────────────────────────────────

    /** Cliente registrado en la sede actual (se crean solos al vender con documento). */
    private Optional<ClientLookupDTO> buscarLocal(String docType, String numero) {
        return clienteService.buscarRegistrado(docType, numero)
                .filter(c -> !ClienteService.SIN_NOMBRE.equals(c.getNombre()))
                .map(c -> ClientLookupDTO.builder()
                        .ok(true).local(true).docType(docType).numero(numero)
                        .clienteId(c.getId())
                        .nombre(c.getNombre())
                        .direccion(c.getDireccion())
                        .email(c.getEmail())
                        .telefono(c.getTelefono())
                        .build());
    }

    /**
     * Llama a PeruAPI. Devuelve null si la key no está configurada.
     * @throws PeruApiException si la API no responde o responde con error.
     */
    private Map<String, Object> consultar(String path) {
        if (!props.isConfigured()) {
            return null;
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.getTimeoutSeconds() * 1000);
        factory.setReadTimeout(props.getTimeoutSeconds() * 1000);
        RestClient client = RestClient.builder()
                .baseUrl(props.getBaseUrl().replaceAll("/+$", ""))
                .requestFactory(factory)
                .build();
        try {
            Map<String, Object> json = client.get()
                    .uri(path + "?summary=0&plan=0")
                    .header("X-API-KEY", props.getKey())
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (json == null) {
                throw new PeruApiException("PeruAPI devolvió una respuesta vacía.");
            }
            return json;
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("PeruAPI {} -> HTTP {}", path, status);
            if (status == 404) {
                return Map.of();
            }
            if (status == 401 || status == 403) {
                throw new PeruApiException("PeruAPI rechazó la API key (revisa PERUAPI_KEY).");
            }
            throw new PeruApiException("PeruAPI respondió con error " + status + ".");
        } catch (PeruApiException e) {
            throw e;
        } catch (Exception e) {
            log.warn("PeruAPI {} no disponible: {}", path, e.getMessage());
            throw new PeruApiException("No se pudo conectar con PeruAPI. Intenta de nuevo o escribe el nombre a mano.");
        }
    }

    private static ClientLookupDTO noConfigurada(String docType, String numero) {
        return error(docType, numero,
                "La consulta en línea de DNI/RUC no está configurada (falta PERUAPI_KEY). Escribe el nombre a mano.");
    }

    private static ClientLookupDTO error(String docType, String numero, String message) {
        return ClientLookupDTO.builder().ok(false).docType(docType).numero(numero).message(message).build();
    }

    private static String text(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    public static class PeruApiException extends RuntimeException {
        public PeruApiException(String message) {
            super(message);
        }
    }
}
