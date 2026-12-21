package com.tomato.live.dao.impl;



import lombok.RequiredArgsConstructor;import com.tomato.live.dao.AssignmentDao;
import com.tomato.live.entity.AssignmentEntity;
import com.tomato.live.entity.AssignmentStatus;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class AssignmentDaoImpl implements AssignmentDao {

    private final AssignmentJpaRepository repository;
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
