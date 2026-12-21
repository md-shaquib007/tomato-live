package com.tomato.live.dispatch.service;

import com.tomato.live.riders.dao.RiderLocationDao.GeoCandidate;
import com.tomato.live.riders.entity.RiderEntity;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class DispatchCandidateSelector {

    public record SelectedCandidate(RiderEntity rider, double distanceMeters) {}

    public Optional<SelectedCandidate> selectNearestEligible(
            List<GeoCandidate> geoCandidates,
            Map<UUID, RiderEntity> ridersById,
            Set<UUID> excludedRiderIds,
            double maxRadiusMeters,
            int riderOfflineSeconds,
            Instant now) {

        if (geoCandidates == null || geoCandidates.isEmpty()) {
            return Optional.empty();
        }

        Instant staleCutoff = now.minusSeconds(riderOfflineSeconds);

        for (GeoCandidate candidate : geoCandidates) {
            if (candidate.distanceMeters() > maxRadiusMeters) {
                continue;
            }
            if (excludedRiderIds != null && excludedRiderIds.contains(candidate.riderId())) {
                continue;
            }
            RiderEntity rider = ridersById.get(candidate.riderId());
            if (rider == null) {
                continue;
            }
            if (!rider.isActive() || !rider.isOnline()) {
                continue;
            }
            if (rider.getLastSeenAt() == null || rider.getLastSeenAt().isBefore(staleCutoff)) {
                continue;
            }
            if (!rider.hasAvailableCapacity()) {
                continue;
            }
            return Optional.of(new SelectedCandidate(rider, candidate.distanceMeters()));
        }

        return Optional.empty();
    }
}
