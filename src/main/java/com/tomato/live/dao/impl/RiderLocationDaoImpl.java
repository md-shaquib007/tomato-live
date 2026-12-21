package com.tomato.live.dao.impl;


import com.tomato.live.dao.RiderLocationDao;
import com.tomato.live.entity.RiderLocationEntity;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class RiderLocationDaoImpl implements RiderLocationDao {

    private static final String GEO_KEY = "riders:geo";
    private static final String HEARTBEAT_PREFIX = "rider:heartbeat:";
    private static final String SNAPSHOT_PREFIX = "rider:location:";

    private final StringRedisTemplate redisTemplate;
    private final RiderLocationJpaRepository historyRepository;

    public RiderLocationDaoImpl(StringRedisTemplate redisTemplate,
                                RiderLocationJpaRepository historyRepository) {
        this.redisTemplate = redisTemplate;
        this.historyRepository = historyRepository;
    }

    @Override
    public void saveGeoLocation(UUID riderId,
                                double latitude,
                                double longitude,
                                Double accuracyMeters,
                                Instant recordedAt,
                                Duration heartbeatTtl) {
        String member = riderId.toString();
        redisTemplate.opsForGeo().add(GEO_KEY, new Point(longitude, latitude), member);
        redisTemplate.opsForValue().set(HEARTBEAT_PREFIX + member, recordedAt.toString(), heartbeatTtl);

        Map<String, String> snapshot = Map.of(
                "lat", Double.toString(latitude),
                "lng", Double.toString(longitude),
                "acc", accuracyMeters != null ? Double.toString(accuracyMeters) : "",
                "ts", recordedAt.toString()
        );
        redisTemplate.opsForHash().putAll(SNAPSHOT_PREFIX + member, snapshot);
    }

    @Override
    public void removeGeoLocation(UUID riderId) {
        String member = riderId.toString();
        redisTemplate.opsForGeo().remove(GEO_KEY, member);
        redisTemplate.delete(HEARTBEAT_PREFIX + member);
    }

    @Override
    public boolean isHeartbeatAlive(UUID riderId) {
        Boolean exists = redisTemplate.hasKey(HEARTBEAT_PREFIX + riderId);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public Optional<LocationSnapshot> getLatestLocation(UUID riderId) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(SNAPSHOT_PREFIX + riderId);
        if (!entries.isEmpty() && entries.get("lat") != null && entries.get("lng") != null && entries.get("ts") != null) {
            double lat = Double.parseDouble(entries.get("lat").toString());
            double lng = Double.parseDouble(entries.get("lng").toString());
            String accStr = entries.get("acc") != null ? entries.get("acc").toString() : "";
            Double acc = accStr.isBlank() ? null : Double.parseDouble(accStr);
            Instant ts = Instant.parse(entries.get("ts").toString());
            return Optional.of(new LocationSnapshot(lat, lng, acc, ts));
        }
        return historyRepository.findTopByRiderIdOrderByRecordedAtDesc(riderId)
                .map(e -> new LocationSnapshot(e.getLatitude(), e.getLongitude(), e.getAccuracyMeters(), e.getRecordedAt()));
    }

    @Override
    public List<GeoCandidate> findNearbyRiders(double latitude, double longitude, double radiusMeters) {
        Circle circle = new Circle(new Point(longitude, latitude), new Distance(radiusMeters, RedisGeoCommands.DistanceUnit.METERS));
        RedisGeoCommands.GeoRadiusCommandArgs args = RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                .includeDistance()
                .sortAscending();

        GeoResults<RedisGeoCommands.GeoLocation<String>> results = redisTemplate.opsForGeo().radius(GEO_KEY, circle, args);
        if (results == null) {
            return Collections.emptyList();
        }
        return results.getContent().stream()
                .map(this::toCandidate)
                .toList();
    }

    @Override
    public RiderLocationEntity saveHistory(RiderLocationEntity entity) {
        return historyRepository.save(entity);
    }

    private GeoCandidate toCandidate(GeoResult<RedisGeoCommands.GeoLocation<String>> result) {
        UUID riderId = UUID.fromString(result.getContent().getName());
        double distanceMeters = result.getDistance() != null ? result.getDistance().getValue() : 0.0;
        return new GeoCandidate(riderId, distanceMeters);
    }
}
