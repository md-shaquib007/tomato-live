package com.tomato.live.dao.impl;


import com.tomato.live.dao.OrderDao;
import com.tomato.live.entity.OrderEntity;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderDaoImpl implements OrderDao {

    private final OrderJpaRepository repository;

    public OrderDaoImpl(OrderJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public OrderEntity save(OrderEntity order) {
        return repository.save(order);
    }

    @Override
    public Optional<OrderEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public Optional<OrderEntity> findByIdForUpdate(UUID id) {
        return repository.findByIdForUpdate(id);
    }

    @Override
    public Optional<OrderEntity> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey) {
        return repository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
    }

    @Override
    public List<OrderEntity> findActiveOrdersByRiderId(UUID riderId) {
        return repository.findActiveOrdersByRiderId(riderId);
    }

    @Override
    public List<OrderEntity> findReadyUnassignedOrders(int limit) {
        return repository.findReadyUnassignedOrders(limit);
    }
}
