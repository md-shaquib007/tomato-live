package com.tomato.live.worker;



import lombok.RequiredArgsConstructor;import lombok.extern.slf4j.Slf4j;import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.dao.OutboxEventDao;
import com.tomato.live.entity.OutboxEventEntity;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.dto.OrderReadyEvent;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class OutboxRelayScheduler {
    private final OutboxEventDao outboxEventDao;
    private final DispatchEventPublisher publisher;
    private final ObjectMapper objectMapper;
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
