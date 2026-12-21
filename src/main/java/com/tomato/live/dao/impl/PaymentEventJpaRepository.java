package com.tomato.live.dao.impl;

import com.tomato.live.entity.PaymentEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface PaymentEventJpaRepository extends JpaRepository<PaymentEventEntity, UUID> {
    Optional<PaymentEventEntity> findByExternalEventId(String externalEventId);
}
