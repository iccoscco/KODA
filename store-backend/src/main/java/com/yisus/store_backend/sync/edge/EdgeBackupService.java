package com.yisus.store_backend.sync.edge;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Copia de seguridad de la base local de la caja, cada hora. Usa VACUUM INTO, que copia
 * una foto consistente aunque la caja esté vendiendo. Se guardan las últimas N copias.
 * Protege lo que todavía no subió a la nube si el archivo principal se daña.
 */
@Service
@Profile("edge")
@Slf4j
public class EdgeBackupService {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private final JdbcTemplate jdbc;
    private final Path dir;
    private final int keep;

    public EdgeBackupService(JdbcTemplate jdbc,
                             @Value("${koda.backup.dir:${KODA_DATA_DIR:./koda-data}/backups}") String dir,
                             @Value("${koda.backup.keep:48}") int keep) {
        this.jdbc = jdbc;
        this.dir = Path.of(dir);
        this.keep = keep;
    }

    @Scheduled(cron = "${koda.backup.cron:0 0 * * * *}")
    public void hourly() {
        backup();
    }

    public Path backup() {
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve("koda-" + LocalDateTime.now().format(STAMP) + ".db");
            Files.deleteIfExists(target);
            jdbc.execute("VACUUM INTO '" + target.toAbsolutePath().toString().replace("'", "''") + "'");
            prune();
            log.info("Copia de seguridad local: {}", target);
            return target;
        } catch (IOException | RuntimeException e) {
            log.error("No se pudo hacer la copia de seguridad local", e);
            return null;
        }
    }

    private void prune() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> backups = files
                    .filter(p -> p.getFileName().toString().matches("koda-\\d{8}-\\d{4}\\.db"))
                    .sorted(Comparator.comparing(Path::getFileName).reversed())
                    .toList();
            for (int i = keep; i < backups.size(); i++) {
                Files.deleteIfExists(backups.get(i));
            }
        }
    }
}
