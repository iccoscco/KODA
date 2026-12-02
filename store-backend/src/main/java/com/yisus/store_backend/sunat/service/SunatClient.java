package com.yisus.store_backend.sunat.service;

import com.yisus.store_backend.sunat.config.SunatProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

/** Cliente HTTP del servicio interno sunat-service (Greenter). */
@Component
@Slf4j
public class SunatClient {

    private final RestClient client;

    public SunatClient(SunatProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        // SUNAT puede tardar: damos margen al servicio puente.
        factory.setReadTimeout(90_000);
        this.client = RestClient.builder()
                .baseUrl(props.getServiceUrl())
                .requestFactory(factory)
                .defaultHeader("X-Service-Token", props.getServiceToken())
                .build();
    }

    /**
     * @throws SunatUnavailableException si el servicio puente o SUNAT no responden
     *                                   (el comprobante queda pendiente y se reintenta).
     */
    public Map<String, Object> post(String path, Map<String, Object> body) {
        try {
            Map<String, Object> res = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return res != null ? res : Map.of();
        } catch (RestClientResponseException e) {
            // 422 = datos inválidos (error nuestro); 502 = fallo hablando con SUNAT.
            log.warn("sunat-service {} -> HTTP {}: {}", path, e.getStatusCode().value(), e.getResponseBodyAsString());
            throw new SunatUnavailableException("sunat-service respondió " + e.getStatusCode().value()
                    + ": " + e.getResponseBodyAsString(), e);
        } catch (Exception e) {
            log.warn("sunat-service {} no disponible: {}", path, e.getMessage());
            throw new SunatUnavailableException("No se pudo contactar al servicio SUNAT: " + e.getMessage(), e);
        }
    }
}
