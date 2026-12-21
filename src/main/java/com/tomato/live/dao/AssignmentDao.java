package com.tomato.live.dao;

import com.tomato.live.entity.AssignmentEntity;

import java.util.Optional;
import java.util.UUID;

public interface AssignmentDao {
    AssignmentEntity save(AssignmentEntity assignment);
    Optional<AssignmentEntity> findActiveByOrderId(UUID orderId);
    boolean existsActiveByOrderId(UUID orderId);
}
