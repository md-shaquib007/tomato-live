package com.tomato.live.dao;

import com.tomato.live.entity.PaymentEventEntity;

import java.util.Optional;

public interface PaymentEventDao {
    PaymentEventEntity save(PaymentEventEntity event);
    Optional<PaymentEventEntity> findByExternalEventId(String externalEventId);
}
