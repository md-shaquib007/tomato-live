package com.tomato.live.dao.impl;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dao.RiderDao;
import com.tomato.live.dao.RiderLocationDao;
import com.tomato.live.entity.RiderEntity;
import com.tomato.live.entity.RiderLocationEntity;
import com.tomato.live.service.EtaCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL-backed RiderLocationDao fallback for single-database free-tier deployments
 * where Redis is not provisioned (TOMATO_INFRA_MODE=db-only).
 */
@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(name = "tomato.infra.mode", havingValue = "db-only")
public class DbOnlyRiderLocationDaoImpl implements RiderLocationDao {

    private final RiderDao riderDao;
    private final RiderLocationJpaRepository historyRepository;
    private final TomatoProperties properties;

    @Override
    public void saveGeoLocation(UUID riderId,
                                double latitude,
                                double longitude,
                                Double accuracyMeters,
                                Instant recordedAt,
                                Duration heartbeatTtl) {
        // RiderEntity snapshot (currentLatitude, currentLongitude, lastSeenAt) is persisted by RiderLocationServiceImpl.
    }

    @Override
    public void removeGeoLocation(UUID riderId) {
        // Handled via RiderEntity.online = false in PostgreSQL.
    }

    @Override
    public boolean isHeartbeatAlive(UUID riderId) {
        Instant cutoff = Instant.now().minusSeconds(properties.getDispatch().getRiderOfflineSeconds());
        return riderDao.findById(riderId)
                .map(r -> r.isOnline() && r.getLastSeenAt() != null && !r.getLastSeenAt().isBefore(cutoff))
                .orElse(false);
    }

    @Override
    public Optional<LocationSnapshot> getLatestLocation(UUID riderId) {
        return riderDao.findById(riderId)
                .filter(r -> r.getCurrentLatitude() != null && r.getCurrentLongitude() != null && r.getLastSeenAt() != null)
                .map(r -> new LocationSnapshot(r.getCurrentLatitude(), r.getCurrentLongitude(), null, r.getLastSeenAt()))
                .or(() -> historyRepository.findTopByRiderIdOrderByRecordedAtDesc(riderId)
                        .map(e -> new LocationSnapshot(e.getLatitude(), e.getLongitude(), e.getAccuracyMeters(), e.getRecordedAt())));
    }

    @Override
    public List<GeoCandidate> findNearbyRiders(double latitude, double longitude, double radiusMeters) {
        Instant cutoff = Instant.now().minusSeconds(properties.getDispatch().getRiderOfflineSeconds());
        List<RiderEntity> online = riderDao.findOnlineActiveRidersWithHeartbeatAfter(cutoff);
        return online.stream()
                .map(r -> new GeoCandidate(
                        r.getId(),
                        EtaCalculator.haversineMeters(latitude, longitude, r.getCurrentLatitude(), r.getCurrentLongitude())))
                .filter(c -> c.distanceMeters() <= radiusMeters)
                .sorted(Comparator.comparingDouble(GeoCandidate::distanceMeters))
                .toList();
    }

    @Override
    public RiderLocationEntity saveHistory(RiderLocationEntity entity) {
        return historyRepository.save(entity);
    }
}
