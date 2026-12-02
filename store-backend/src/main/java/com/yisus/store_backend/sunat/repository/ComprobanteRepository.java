package com.yisus.store_backend.sunat.repository;

import com.yisus.store_backend.sunat.model.Comprobante;
import com.yisus.store_backend.sunat.model.ComprobanteStatus;
import com.yisus.store_backend.sunat.model.DocumentType;
import com.yisus.store_backend.sunat.model.SunatEnvio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    @Query("SELECT c FROM Comprobante c WHERE c.order.id = :orderId")
    Optional<Comprobante> findByOrderId(@Param("orderId") Long orderId);

    @Query("SELECT c FROM Comprobante c WHERE c.order.id IN :orderIds")
    List<Comprobante> findByOrderIdIn(@Param("orderIds") Collection<Long> orderIds);

    List<Comprobante> findByTipoDocAndEstadoOrderByFechaEmisionAscCorrelativoAsc(DocumentType tipoDoc, ComprobanteStatus estado);

    List<Comprobante> findTop500ByOrderByCreatedAtDesc();

    /**
     * Panel de clientes: [sedeId, tipoDoc, número, vigentes, anulados, total vigente, última compra]
     * de los documentos indicados, por sede.
     */
    @Query("""
            SELECT c.sede.id, c.clienteTipoDoc, c.clienteNumero,
                   SUM(CASE WHEN c.estado IN (com.yisus.store_backend.sunat.model.ComprobanteStatus.ANULADO,
                                              com.yisus.store_backend.sunat.model.ComprobanteStatus.ANULACION_PENDIENTE) THEN 0 ELSE 1 END),
                   SUM(CASE WHEN c.estado IN (com.yisus.store_backend.sunat.model.ComprobanteStatus.ANULADO,
                                              com.yisus.store_backend.sunat.model.ComprobanteStatus.ANULACION_PENDIENTE) THEN 1 ELSE 0 END),
                   SUM(CASE WHEN c.estado IN (com.yisus.store_backend.sunat.model.ComprobanteStatus.ANULADO,
                                              com.yisus.store_backend.sunat.model.ComprobanteStatus.ANULACION_PENDIENTE) THEN 0 ELSE c.total END),
                   MAX(c.createdAt)
            FROM Comprobante c
            WHERE c.clienteNumero IN :numeros
            GROUP BY c.sede.id, c.clienteTipoDoc, c.clienteNumero
            """)
    List<Object[]> statsClientes(@Param("numeros") Collection<String> numeros);

    /** Historial de un cliente registrado: sus comprobantes en su sede. */
    List<Comprobante> findBySede_IdAndClienteTipoDocAndClienteNumeroOrderByCreatedAtDesc(Long sedeId, String clienteTipoDoc, String clienteNumero);

    List<Comprobante> findByClienteTipoDocAndClienteNumeroOrderByCreatedAtDesc(String clienteTipoDoc, String clienteNumero);

    /** Último cliente usado con ese documento (buscador de DNI/RUC sin gastar la API). */
    Optional<Comprobante> findFirstByClienteTipoDocAndClienteNumeroOrderByCreatedAtDesc(String clienteTipoDoc, String clienteNumero);

    long countByTipoDocAndEstado(DocumentType tipoDoc, ComprobanteStatus estado);

    long countByEstado(ComprobanteStatus estado);

    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(c) FROM Comprobante c WHERE c.envio = :envio OR c.anulacionEnvio = :envio")
    long countByAnyEnvio(@Param("envio") SunatEnvio envio);

    List<Comprobante> findByEnvio(SunatEnvio envio);

    List<Comprobante> findByAnulacionEnvio(SunatEnvio envio);

    List<Comprobante> findByEstadoIn(Collection<ComprobanteStatus> estados);
}
