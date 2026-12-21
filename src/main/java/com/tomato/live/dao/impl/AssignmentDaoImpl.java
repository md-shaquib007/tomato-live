package com.tomato.live.dao.impl;


import com.tomato.live.dao.AssignmentDao;
import com.tomato.live.entity.AssignmentEntity;
import com.tomato.live.entity.AssignmentStatus;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class AssignmentDaoImpl implements AssignmentDao {

    private final AssignmentJpaRepository repository;

    public AssignmentDaoImpl(AssignmentJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public AssignmentEntity save(AssignmentEntity assignment) {
        return repository.save(assignment);
    }

    @Override
    public Optional<AssignmentEntity> findActiveByOrderId(UUID orderId) {
        return repository.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE);
    }

    @Override
    public boolean existsActiveByOrderId(UUID orderId) {
        return repository.existsByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE);
    }
}
