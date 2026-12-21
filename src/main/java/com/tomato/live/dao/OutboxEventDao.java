package com.tomato.live.dao;

import com.tomato.live.entity.OutboxEventEntity;

import java.util.List;

public interface OutboxEventDao {
    OutboxEventEntity save(OutboxEventEntity event);
    List<OutboxEventEntity> findUnpublished();
}
