package com.tomato.live.dao.impl;

import com.tomato.live.entity.RiderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface RiderJpaRepository extends JpaRepository<RiderEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RiderEntity r WHERE r.id = :id")
    Optional<RiderEntity> findByIdForUpdate(@Param("id") UUID id);

    Optional<RiderEntity> findByUserId(UUID userId);

    List<RiderEntity> findAllByIdIn(List<UUID> ids);
    List<RiderEntity> findByActiveFalse();

    @Query("SELECT COUNT(r) FROM RiderEntity r WHERE r.online = true AND (r.lastSeenAt IS NULL OR r.lastSeenAt < :cutoff)")
    long countStaleOnlineRiders(@Param("cutoff") Instant cutoff);

    @Query("SELECT r.id FROM RiderEntity r WHERE r.online = true AND (r.lastSeenAt IS NULL OR r.lastSeenAt < :cutoff)")
    List<UUID> findStaleOnlineRiderIds(@Param("cutoff") Instant cutoff);

    @Query("SELECT r FROM RiderEntity r WHERE r.active = true AND r.online = true AND r.lastSeenAt >= :cutoff AND r.currentLatitude IS NOT NULL AND r.currentLongitude IS NOT NULL")
    List<RiderEntity> findOnlineActiveRidersWithHeartbeatAfter(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("UPDATE RiderEntity r SET r.online = false WHERE r.online = true AND (r.lastSeenAt IS NULL OR r.lastSeenAt < :cutoff)")
    int markStaleRidersOffline(@Param("cutoff") Instant cutoff);
}
