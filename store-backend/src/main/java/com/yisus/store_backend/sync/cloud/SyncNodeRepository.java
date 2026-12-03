package com.yisus.store_backend.sync.cloud;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SyncNodeRepository extends JpaRepository<SyncNode, Long> {

    List<SyncNode> findByCashRegisterIdAndIsActiveTrue(Long cashRegisterId);

    boolean existsByCashRegisterIdAndIsActiveTrue(Long cashRegisterId);
}
