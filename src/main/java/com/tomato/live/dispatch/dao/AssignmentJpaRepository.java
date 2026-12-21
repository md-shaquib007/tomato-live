package com.tomato.live.dispatch.dao;

import com.tomato.live.dispatch.entity.AssignmentEntity;
import com.tomato.live.dispatch.entity.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface AssignmentJpaRepository extends JpaRepository<AssignmentEntity, UUID> {
    Optional<AssignmentEntity> findByOrderIdAndStatus(UUID orderId, AssignmentStatus status);
    boolean existsByOrderIdAndStatus(UUID orderId, AssignmentStatus status);
}
