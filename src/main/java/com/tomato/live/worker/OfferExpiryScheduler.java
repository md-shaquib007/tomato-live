package com.tomato.live.worker;

import com.tomato.live.dao.OfferDao;
import com.tomato.live.entity.DispatchOfferEntity;
import com.tomato.live.entity.OfferStatus;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.dto.OrderReadyEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class OfferExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(OfferExpiryScheduler.class);

    private final OfferDao offerDao;
    private final DispatchEventPublisher publisher;
    private final MeterRegistry meterRegistry;

    public OfferExpiryScheduler(OfferDao offerDao,
                                DispatchEventPublisher publisher,
                                MeterRegistry meterRegistry) {
        this.offerDao = offerDao;
        this.publisher = publisher;
        this.meterRegistry = meterRegistry;
    }

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void expireStaleOffers() {
        Instant now = Instant.now();
        List<DispatchOfferEntity> expired = offerDao.findExpiredActiveOffers(now);
        for (DispatchOfferEntity offer : expired) {
            offerDao.findByIdForUpdate(offer.getId()).ifPresent(locked -> {
                if (locked.getStatus() == OfferStatus.ACTIVE && !locked.getExpiresAt().isAfter(now)) {
                    locked.setStatus(OfferStatus.EXPIRED);
                    offerDao.save(locked);
                    meterRegistry.counter("tomato.dispatch.offer.expired").increment();
                    log.info("Offer expired: offerId={}, orderId={}, riderId={}",
                            locked.getId(), locked.getOrderId(), locked.getRiderId());
                    publisher.publishOrderReady(new OrderReadyEvent(UUID.randomUUID(), locked.getOrderId(), now));
                }
            });
        }
    }
}
