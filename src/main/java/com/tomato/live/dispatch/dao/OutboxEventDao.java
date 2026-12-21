package com.tomato.live.dispatch.dao;

import com.tomato.live.dispatch.entity.OutboxEventEntity;

import java.util.List;

public interface OutboxEventDao {
    OutboxEventEntity save(OutboxEventEntity event);
    List<OutboxEventEntity> findUnpublished();
}
