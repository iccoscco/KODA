package com.yisus.store_backend.sunat.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuración de la facturación electrónica. Solo ambiente BETA por ahora:
 * el servicio sunat-service rechaza cualquier otro ambiente.
 */
@Component
@ConfigurationProperties(prefix = "sunat")
@Getter
@Setter
public class SunatProperties {

    /** Si es false solo se permiten recibos internos (no se contacta a SUNAT). */
    private boolean enabled = true;

    /** URL interna del servicio Greenter (no se expone a internet). */
    private String serviceUrl = "http://localhost:9090";

    /** Token compartido con sunat-service (cabecera X-Service-Token). */
    private String serviceToken = "dev-token-cambiar";

    /** Carpeta PRIVADA donde se guardan XML y CDR (no se sirve por HTTP). */
    private String filesDir = "sunat-files";

    private String serieRecibo = "R001";
    private String serieBoleta = "B001";
    private String serieFactura = "F001";

    /**
     * Primer correlativo de cada serie al crearla. En beta, SUNAT rechaza (1033) un
     * correlativo ya registrado por cualquiera que use el mismo RUC de pruebas;
     * si pasa, sube este valor.
     */
    private int startNumber = 1;

    /** Emisor impreso en boletas y facturas: debe coincidir con el RUC del XML (datos de PRUEBA en beta). */
    private String issuerRuc = "20000000001";
    private String issuerName = "EMPRESA DE PRUEBA SAC";
    private String issuerAddress = "AV PRUEBA 123 - LIMA - LIMA - LIMA";

    /** Leyenda al pie de boletas y facturas. Vacío para ocultarla. */
    private String environmentLabel = "DOCUMENTO DE PRUEBA - AMBIENTE BETA SUNAT";

    /** Hora (Lima) del envío automático del resumen diario de boletas. */
    private String resumenCron = "0 0 23 * * *";
}
