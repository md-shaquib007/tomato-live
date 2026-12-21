package com.tomato.live.payments.dao;

import com.tomato.live.payments.entity.PaymentEventEntity;

import java.util.Optional;

public interface PaymentEventDao {
    PaymentEventEntity save(PaymentEventEntity event);
    Optional<PaymentEventEntity> findByExternalEventId(String externalEventId);
}
