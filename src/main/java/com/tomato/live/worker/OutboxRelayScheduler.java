package com.tomato.live.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.dao.OutboxEventDao;
import com.tomato.live.entity.OutboxEventEntity;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.dto.OrderReadyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxEventDao outboxEventDao;
    private final DispatchEventPublisher publisher;
    private final ObjectMapper objectMapper;

    public OutboxRelayScheduler(OutboxEventDao outboxEventDao,
                                DispatchEventPublisher publisher,
                                ObjectMapper objectMapper) {
        this.outboxEventDao = outboxEventDao;
        this.publisher = publisher;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void relayOutboxEvents() {
        List<OutboxEventEntity> pending = outboxEventDao.findUnpublished();
        for (OutboxEventEntity outbox : pending) {
            try {
                if ("ORDER_READY".equals(outbox.getEventType())) {
                    OrderReadyEvent event = objectMapper.readValue(outbox.getPayload(), OrderReadyEvent.class);
                    publisher.publishOrderReady(event);
                }
                outbox.setPublished(true);
                outbox.setPublishedAt(Instant.now());
                outboxEventDao.save(outbox);
            } catch (Exception ex) {
                log.warn("Failed to relay outbox event {}: {}", outbox.getId(), ex.getMessage());
            }
        }
    }
}
