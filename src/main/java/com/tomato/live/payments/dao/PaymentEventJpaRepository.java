package com.tomato.live.payments.dao;

import com.tomato.live.payments.entity.PaymentEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface PaymentEventJpaRepository extends JpaRepository<PaymentEventEntity, UUID> {
    Optional<PaymentEventEntity> findByExternalEventId(String externalEventId);
}
