package com.tomato.live.dao.impl;

import com.tomato.live.entity.AssignmentEntity;
import com.tomato.live.entity.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface AssignmentJpaRepository extends JpaRepository<AssignmentEntity, UUID> {
    Optional<AssignmentEntity> findByOrderIdAndStatus(UUID orderId, AssignmentStatus status);
    boolean existsByOrderIdAndStatus(UUID orderId, AssignmentStatus status);
}
