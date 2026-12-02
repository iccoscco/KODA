package com.yisus.store_backend.sunat.service;

import com.yisus.store_backend.sunat.config.SunatProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/**
 * Guarda XML y CDR en una carpeta privada (fuera de /uploads, que sí se sirve por HTTP).
 * Solo se entregan a usuarios autenticados mediante {@code /comprobantes/{id}/xml|cdr}.
 */
@Component
@RequiredArgsConstructor
public class SunatFileStore {

    private final SunatProperties props;

    /** @return ruta relativa guardada en BD (ej. xml/20000000001-01-F001-1.xml). */
    public String saveBase64(String subdir, String fileName, String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        Path root = root();
        Path target = root.resolve(subdir).resolve(sanitize(fileName)).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Ruta inválida");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, Base64.getDecoder().decode(base64));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return subdir + "/" + target.getFileName();
    }

    public Path resolve(String relativePath) {
        Path root = root();
        Path p = root.resolve(relativePath).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("Ruta inválida");
        }
        return p;
    }

    private Path root() {
        return Path.of(props.getFilesDir()).toAbsolutePath().normalize();
    }

    private static String sanitize(String name) {
        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
