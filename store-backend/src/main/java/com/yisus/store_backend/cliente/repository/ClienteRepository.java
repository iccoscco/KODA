package com.yisus.store_backend.cliente.repository;

import com.yisus.store_backend.cliente.model.Cliente;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    /** Cliente de una sede concreta (alta automática al vender). */
    Optional<Cliente> findFirstBySede_IdAndDocTypeAndNumero(Long sedeId, String docType, String numero);

    /** Para el buscador de la venta (el filtro de sede limita a la sede actual). */
    Optional<Cliente> findFirstByDocTypeAndNumeroOrderByUpdatedAtDesc(String docType, String numero);

    @Query("""
            SELECT c FROM Cliente c
            WHERE LOWER(c.nombre) LIKE :q OR LOWER(c.numero) LIKE :q
               OR LOWER(COALESCE(c.email, '')) LIKE :q
               OR COALESCE(c.telefono, '') LIKE :q OR COALESCE(c.telefono2, '') LIKE :q
            ORDER BY c.updatedAt DESC
            """)
    List<Cliente> buscar(@Param("q") String q, Pageable pageable);
}
