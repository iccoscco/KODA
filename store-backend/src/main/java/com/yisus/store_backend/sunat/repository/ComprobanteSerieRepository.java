package com.yisus.store_backend.sunat.repository;

import com.yisus.store_backend.sunat.model.ComprobanteSerie;
import com.yisus.store_backend.sunat.model.DocumentType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ComprobanteSerieRepository extends JpaRepository<ComprobanteSerie, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ComprobanteSerie s WHERE s.tipoDoc = :tipo AND s.serie = :serie")
    Optional<ComprobanteSerie> findForUpdate(@Param("tipo") DocumentType tipo, @Param("serie") String serie);
}
