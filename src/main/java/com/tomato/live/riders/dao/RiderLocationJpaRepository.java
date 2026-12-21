package com.tomato.live.riders.dao;

import com.tomato.live.riders.entity.RiderLocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface RiderLocationJpaRepository extends JpaRepository<RiderLocationEntity, UUID> {
    Optional<RiderLocationEntity> findTopByRiderIdOrderByRecordedAtDesc(UUID riderId);
}
