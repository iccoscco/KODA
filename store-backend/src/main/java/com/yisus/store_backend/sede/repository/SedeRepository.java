package com.yisus.store_backend.sede.repository;

import com.yisus.store_backend.sede.model.Sede;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SedeRepository extends JpaRepository<Sede, Long> {
    List<Sede> findAllByOrderByNombreAsc();

    List<Sede> findAllByIsActiveTrueOrderByNombreAsc();

    Optional<Sede> findFirstByOrderByIdAsc();

    Optional<Sede> findByNombreIgnoreCase(String nombre);

    /** Cajas de la sede (nativa: cuenta aunque el filtro de sede esté activo). */
    @org.springframework.data.jpa.repository.Query(value = "SELECT COUNT(*) FROM cash_register WHERE sede_id = :sedeId", nativeQuery = true)
    long countCajas(@org.springframework.data.repository.query.Param("sedeId") Long sedeId);
}
