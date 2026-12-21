package com.tomato.live.payments.dao;

import com.tomato.live.payments.entity.PaymentEventEntity;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class PaymentEventDaoImpl implements PaymentEventDao {

    private final PaymentEventJpaRepository repository;

    public PaymentEventDaoImpl(PaymentEventJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public PaymentEventEntity save(PaymentEventEntity event) {
        return repository.save(event);
    }

    @Override
    public Optional<PaymentEventEntity> findByExternalEventId(String externalEventId) {
        return repository.findByExternalEventId(externalEventId);
    }
}
