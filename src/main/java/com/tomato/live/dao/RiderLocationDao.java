package com.tomato.live.dao;

import com.tomato.live.entity.RiderLocationEntity;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderLocationDao {

    record GeoCandidate(UUID riderId, double distanceMeters) {}

    record LocationSnapshot(double latitude, double longitude, Double accuracyMeters, Instant recordedAt) {}

    void saveGeoLocation(UUID riderId, double latitude, double longitude, Double accuracyMeters, Instant recordedAt, Duration heartbeatTtl);

    void removeGeoLocation(UUID riderId);

    boolean isHeartbeatAlive(UUID riderId);

    Optional<LocationSnapshot> getLatestLocation(UUID riderId);

    List<GeoCandidate> findNearbyRiders(double latitude, double longitude, double radiusMeters);

    RiderLocationEntity saveHistory(RiderLocationEntity entity);
}
