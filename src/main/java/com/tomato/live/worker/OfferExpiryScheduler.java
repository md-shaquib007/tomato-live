package com.tomato.live.worker;



import lombok.RequiredArgsConstructor;import lombok.extern.slf4j.Slf4j;import com.tomato.live.dao.OfferDao;
import com.tomato.live.entity.DispatchOfferEntity;
import com.tomato.live.entity.OfferStatus;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.dto.OrderReadyEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class OfferExpiryScheduler {
    private final OfferDao offerDao;
    private final DispatchEventPublisher publisher;
    private final MeterRegistry meterRegistry;

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void expireStaleOffers() {
        Instant now = Instant.now();
        List<DispatchOfferEntity> expired = offerDao.findExpiredActiveOffers(now);
        List<OrderReadyEvent> eventsToPublish = new ArrayList<>();
        for (DispatchOfferEntity offer : expired) {
            offerDao.findByIdForUpdate(offer.getId()).ifPresent(locked -> {
                if (locked.getStatus() == OfferStatus.ACTIVE && !locked.getExpiresAt().isAfter(now)) {
                    locked.setStatus(OfferStatus.EXPIRED);
                    offerDao.save(locked);
                    meterRegistry.counter("tomato.dispatch.offer.expired").increment();
                    log.info("Offer expired: offerId={}, orderId={}, riderId={}",
                            locked.getId(), locked.getOrderId(), locked.getRiderId());
                    eventsToPublish.add(new OrderReadyEvent(UUID.randomUUID(), locked.getOrderId(), now));
                }
            });
        }
        if (!eventsToPublish.isEmpty()) {
            Runnable publishTask = () -> eventsToPublish.forEach(publisher::publishOrderReady);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        publishTask.run();
                    }
                });
            } else {
                publishTask.run();
            }
        }
    }
}
