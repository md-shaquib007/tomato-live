package com.tomato.live.dispatch.service;

import com.tomato.live.dispatch.service.DispatchCandidateSelector.SelectedCandidate;
import com.tomato.live.riders.dao.RiderLocationDao.GeoCandidate;
import com.tomato.live.riders.entity.RiderEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DispatchCandidateSelectorTest {

    private final DispatchCandidateSelector selector = new DispatchCandidateSelector();

    @Test
    void choosesNearestEligibleRiderAndIgnoresIneligible() {
        Instant now = Instant.parse("2025-01-01T10:00:00Z");

        RiderEntity offlineRider = rider(true, false, now.minusSeconds(5), 2, 0);
        RiderEntity staleRider = rider(true, true, now.minusSeconds(120), 2, 0);
        RiderEntity fullRider = rider(true, true, now.minusSeconds(5), 2, 2);
        RiderEntity outOfRadiusRider = rider(true, true, now.minusSeconds(5), 2, 0);
        RiderEntity eligibleNear = rider(true, true, now.minusSeconds(5), 2, 1);
        RiderEntity eligibleFar = rider(true, true, now.minusSeconds(5), 2, 0);

        List<GeoCandidate> candidates = List.of(
                new GeoCandidate(offlineRider.getId(), 100),
                new GeoCandidate(staleRider.getId(), 200),
                new GeoCandidate(fullRider.getId(), 300),
                new GeoCandidate(eligibleNear.getId(), 500),
                new GeoCandidate(eligibleFar.getId(), 1200),
                new GeoCandidate(outOfRadiusRider.getId(), 6000)
        );

        Map<UUID, RiderEntity> map = Map.of(
                offlineRider.getId(), offlineRider,
                staleRider.getId(), staleRider,
                fullRider.getId(), fullRider,
                eligibleNear.getId(), eligibleNear,
                eligibleFar.getId(), eligibleFar,
                outOfRadiusRider.getId(), outOfRadiusRider
        );

        Optional<SelectedCandidate> selected = selector.selectNearestEligible(
                candidates, map, Set.of(), 5000, 60, now);

        assertThat(selected).isPresent();
        assertThat(selected.get().rider().getId()).isEqualTo(eligibleNear.getId());
    }

    @Test
    void respectsRadiusAndExcludedRiders() {
        Instant now = Instant.parse("2025-01-01T10:00:00Z");
        RiderEntity r1 = rider(true, true, now, 2, 0);
        RiderEntity r2 = rider(true, true, now, 2, 0);

        List<GeoCandidate> candidates = List.of(
                new GeoCandidate(r1.getId(), 400),
                new GeoCandidate(r2.getId(), 5500)
        );
        Map<UUID, RiderEntity> map = Map.of(r1.getId(), r1, r2.getId(), r2);

        Optional<SelectedCandidate> selected = selector.selectNearestEligible(
                candidates, map, Set.of(r1.getId()), 5000, 60, now);

        assertThat(selected).isEmpty();
    }

    private RiderEntity rider(boolean active, boolean online, Instant lastSeen, int capacity, int load) {
        RiderEntity r = new RiderEntity();
        r.setId(UUID.randomUUID());
        r.setActive(active);
        r.setOnline(online);
        r.setLastSeenAt(lastSeen);
        r.setCapacity(capacity);
        r.setCurrentLoad(load);
        return r;
    }
}
