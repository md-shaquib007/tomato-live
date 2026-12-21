package com.tomato.live.dao.impl;



import lombok.RequiredArgsConstructor;import com.tomato.live.dao.PaymentEventDao;
import com.tomato.live.entity.PaymentEventEntity;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PaymentEventDaoImpl implements PaymentEventDao {

    private final PaymentEventJpaRepository repository;
    @Override
    public PaymentEventEntity save(PaymentEventEntity event) {
        return repository.save(event);
    }

    @Override
    public Optional<PaymentEventEntity> findByExternalEventId(String externalEventId) {
        return repository.findByExternalEventId(externalEventId);
    }
}
