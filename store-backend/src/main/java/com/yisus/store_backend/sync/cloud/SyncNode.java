package com.yisus.store_backend.sync.cloud;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Caja instalada (app de escritorio) vinculada a una caja de la nube.
 * Mientras esté activa, solo ella vende en esa caja: es dueña de sus series y su saldo.
 */
@Entity
@Table(name = "sync_nodes")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SyncNode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sede_id", nullable = false)
    private Long sedeId;

    @Column(name = "cash_register_id", nullable = false)
    private Long cashRegisterId;

    @Column(name = "device_name", length = 120)
    private String deviceName;

    /** SHA-256 del token de la caja (el token en claro solo lo conoce la caja). */
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive;

    @Column(name = "registered_by")
    private String registeredBy;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    @Column(name = "events_applied", nullable = false)
    private Long eventsApplied;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
