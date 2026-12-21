package com.tomato.live.dao.impl;


import com.tomato.live.dao.OutboxEventDao;
import com.tomato.live.entity.OutboxEventEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class OutboxEventDaoImpl implements OutboxEventDao {

    private final OutboxEventJpaRepository repository;

    public OutboxEventDaoImpl(OutboxEventJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public OutboxEventEntity save(OutboxEventEntity event) {
        return repository.save(event);
    }

    @Override
    public List<OutboxEventEntity> findUnpublished() {
        return repository.findTop50UnpublishedForUpdateSkipLocked();
    }
}
