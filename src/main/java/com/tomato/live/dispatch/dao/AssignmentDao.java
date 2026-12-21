package com.tomato.live.dispatch.dao;

import com.tomato.live.dispatch.entity.AssignmentEntity;

import java.util.Optional;
import java.util.UUID;

public interface AssignmentDao {
    AssignmentEntity save(AssignmentEntity assignment);
    Optional<AssignmentEntity> findActiveByOrderId(UUID orderId);
    boolean existsActiveByOrderId(UUID orderId);
}
