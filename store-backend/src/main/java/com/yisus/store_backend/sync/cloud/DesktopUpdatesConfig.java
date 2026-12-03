package com.yisus.store_backend.sync.cloud;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/**
 * Actualizaciones de la app KODA Caja. Las cajas consultan {@code /api/updates/latest.yml}
 * (electron-updater) y bajan el instalador nuevo de aquí. Publicar una versión = copiar en
 * la carpeta {@code app.updates-dir} los archivos que genera {@code npm run dist}:
 * latest.yml, "KODA Caja Setup X.Y.Z.exe" y su .blockmap.
 */
@Configuration
@Profile("!edge")
public class DesktopUpdatesConfig implements WebMvcConfigurer {

    @Value("${app.updates-dir:updates}")
    private String updatesDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/updates/**")
                .addResourceLocations(Path.of(updatesDir).toAbsolutePath().toUri().toString())
                // latest.yml debe leerse siempre fresco; los instaladores llevan la versión en el nombre.
                .setCacheControl(CacheControl.noCache());
    }
}
