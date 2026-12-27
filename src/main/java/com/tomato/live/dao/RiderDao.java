package com.tomato.live.dao;

import com.tomato.live.entity.RiderEntity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderDao {
    RiderEntity save(RiderEntity rider);
    Optional<RiderEntity> findById(UUID id);
    Optional<RiderEntity> findByIdForUpdate(UUID id);
    Optional<RiderEntity> findByUserId(UUID userId);
    List<RiderEntity> findAllByIdIn(List<UUID> ids);
    List<RiderEntity> findPendingVerification();
    long countStaleOnlineRiders(Instant cutoff);
    List<UUID> findStaleOnlineRiderIds(Instant cutoff);
    List<RiderEntity> findOnlineActiveRidersWithHeartbeatAfter(Instant cutoff);
    int markStaleRidersOffline(Instant cutoff);
}
