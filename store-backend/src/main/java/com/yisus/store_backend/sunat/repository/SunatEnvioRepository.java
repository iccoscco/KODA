package com.yisus.store_backend.sunat.repository;

import com.yisus.store_backend.sunat.model.EnvioStatus;
import com.yisus.store_backend.sunat.model.SunatEnvio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SunatEnvioRepository extends JpaRepository<SunatEnvio, Long> {
    List<SunatEnvio> findByEstado(EnvioStatus estado);

    List<SunatEnvio> findTop300ByOrderByCreatedAtDesc();

    /**
     * Último correlativo del día para el grupo (RC/RA) en TODAS las sedes: el nombre del archivo
     * (RUC-RC-fecha-N) es único por RUC. Consulta nativa a propósito, para no pasar por el filtro de sede.
     */
    @org.springframework.data.jpa.repository.Query(value =
            "SELECT COALESCE(MAX(correlativo), 0) FROM sunat_envios WHERE grupo = :grupo AND fecha_envio = :fecha",
            nativeQuery = true)
    int maxCorrelativo(@org.springframework.data.repository.query.Param("grupo") String grupo,
                       @org.springframework.data.repository.query.Param("fecha") LocalDate fechaEnvio);
}
