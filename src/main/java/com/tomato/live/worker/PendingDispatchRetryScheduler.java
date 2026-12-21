package com.tomato.live.worker;



import lombok.RequiredArgsConstructor;import lombok.extern.slf4j.Slf4j;import com.tomato.live.dao.OfferDao;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.dto.OrderReadyEvent;
import com.tomato.live.dao.OrderDao;
import com.tomato.live.entity.OrderEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class PendingDispatchRetryScheduler {
    private final OrderDao orderDao;
    private final OfferDao offerDao;
    private final DispatchEventPublisher publisher;
    @Scheduled(fixedDelay = 10000)
    @Transactional(readOnly = true)
    public void retryUnassignedReadyOrders() {
        Instant now = Instant.now();
        List<OrderEntity> pendingOrders = orderDao.findReadyUnassignedOrders(50);
        for (OrderEntity order : pendingOrders) {
            if (offerDao.findActiveOfferByOrderId(order.getId(), now).isEmpty()) {
                log.debug("Re-enqueueing unassigned READY order for dispatch: orderId={}", order.getId());
                publisher.publishOrderReady(new OrderReadyEvent(UUID.randomUUID(), order.getId(), order.getReadyAt()));
            }
        }
    }
}
