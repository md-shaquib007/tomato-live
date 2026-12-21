package com.tomato.live.orders.dao;

import com.tomato.live.orders.entity.OrderEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OrderJpaRepository extends JpaRepository<OrderEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrderEntity o WHERE o.id = :id")
    Optional<OrderEntity> findByIdForUpdate(@Param("id") UUID id);

    Optional<OrderEntity> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    @Query("SELECT o FROM OrderEntity o WHERE o.assignedRiderId = :riderId AND o.status IN ('READY', 'PICKED_UP')")
    List<OrderEntity> findActiveOrdersByRiderId(@Param("riderId") UUID riderId);

    @Query(value = "SELECT * FROM orders WHERE status = 'READY' AND assigned_rider_id IS NULL ORDER BY ready_at ASC LIMIT :limit", nativeQuery = true)
    List<OrderEntity> findReadyUnassignedOrders(@Param("limit") int limit);
}
