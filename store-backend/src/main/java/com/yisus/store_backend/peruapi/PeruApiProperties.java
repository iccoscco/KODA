package com.yisus.store_backend.peruapi;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuración de PeruAPI (consulta de DNI y RUC). La key vive solo en el backend
 * (variable PERUAPI_KEY) y nunca se envía al navegador.
 */
@Component
@ConfigurationProperties(prefix = "peruapi")
@Getter
@Setter
public class PeruApiProperties {

    /** API key de PeruAPI. Vacía = consulta externa desactivada (solo búsqueda local). */
    private String key = "";

    private String baseUrl = "https://peruapi.com/api";

    /** Segundos de espera por respuesta de PeruAPI (jyza usaba 15). */
    private int timeoutSeconds = 15;

    public boolean isConfigured() {
        return key != null && !key.isBlank() && baseUrl != null && !baseUrl.isBlank();
    }
}
