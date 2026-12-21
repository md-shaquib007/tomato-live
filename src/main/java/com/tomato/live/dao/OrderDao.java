package com.tomato.live.dao;

import com.tomato.live.entity.OrderEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderDao {
    OrderEntity save(OrderEntity order);
    Optional<OrderEntity> findById(UUID id);
    Optional<OrderEntity> findByIdForUpdate(UUID id);
    Optional<OrderEntity> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);
    List<OrderEntity> findActiveOrdersByRiderId(UUID riderId);
    List<OrderEntity> findReadyUnassignedOrders(int limit);
}
