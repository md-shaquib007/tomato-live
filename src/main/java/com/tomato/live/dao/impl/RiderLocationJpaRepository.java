package com.tomato.live.dao.impl;

import com.tomato.live.entity.RiderLocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface RiderLocationJpaRepository extends JpaRepository<RiderLocationEntity, UUID> {
    Optional<RiderLocationEntity> findTopByRiderIdOrderByRecordedAtDesc(UUID riderId);
}
