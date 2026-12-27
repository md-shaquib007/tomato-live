package com.tomato.live.dao.impl;



import lombok.RequiredArgsConstructor;import com.tomato.live.dao.RiderDao;
import com.tomato.live.entity.RiderEntity;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class RiderDaoImpl implements RiderDao {

    private final RiderJpaRepository repository;
    @Override
    public RiderEntity save(RiderEntity rider) {
        return repository.save(rider);
    }

    @Override
    public Optional<RiderEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public Optional<RiderEntity> findByIdForUpdate(UUID id) {
        return repository.findByIdForUpdate(id);
    }

    @Override
    public Optional<RiderEntity> findByUserId(UUID userId) {
        return repository.findByUserId(userId);
    }

    @Override
    public List<RiderEntity> findAllByIdIn(List<UUID> ids) {
        return repository.findAllByIdIn(ids);
    }

    @Override
    public List<RiderEntity> findPendingVerification() {
        return repository.findByActiveFalse();
    }

    @Override
    public long countStaleOnlineRiders(Instant cutoff) {
        return repository.countStaleOnlineRiders(cutoff);
    }

    @Override
    public List<UUID> findStaleOnlineRiderIds(Instant cutoff) {
        return repository.findStaleOnlineRiderIds(cutoff);
    }

    @Override
    public List<RiderEntity> findOnlineActiveRidersWithHeartbeatAfter(Instant cutoff) {
        return repository.findOnlineActiveRidersWithHeartbeatAfter(cutoff);
    }

    @Override
    public int markStaleRidersOffline(Instant cutoff) {
        return repository.markStaleRidersOffline(cutoff);
    }
}
