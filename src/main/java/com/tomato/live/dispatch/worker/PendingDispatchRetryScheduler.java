package com.tomato.live.dispatch.worker;

import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.dispatch.queue.DispatchEventPublisher;
import com.tomato.live.dispatch.queue.OrderReadyEvent;
import com.tomato.live.orders.dao.OrderDao;
import com.tomato.live.orders.entity.OrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class PendingDispatchRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(PendingDispatchRetryScheduler.class);

    private final OrderDao orderDao;
    private final OfferDao offerDao;
    private final DispatchEventPublisher publisher;

    public PendingDispatchRetryScheduler(OrderDao orderDao,
                                         OfferDao offerDao,
                                         DispatchEventPublisher publisher) {
        this.orderDao = orderDao;
        this.offerDao = offerDao;
        this.publisher = publisher;
    }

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
