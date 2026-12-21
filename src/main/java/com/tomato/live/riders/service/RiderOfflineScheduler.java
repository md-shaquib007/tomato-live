package com.tomato.live.riders.service;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.riders.dao.RiderDao;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RiderOfflineScheduler {

    private static final Logger log = LoggerFactory.getLogger(RiderOfflineScheduler.class);

    private final RiderDao riderDao;
    private final TomatoProperties properties;
    private final AtomicLong staleRiderCount = new AtomicLong(0);

    public RiderOfflineScheduler(RiderDao riderDao,
                                 TomatoProperties properties,
                                 MeterRegistry meterRegistry) {
        this.riderDao = riderDao;
        this.properties = properties;
        Gauge.builder("tomato.riders.stale_count", staleRiderCount, AtomicLong::get)
                .description("Number of riders detected as stale/offline")
                .register(meterRegistry);
    }

    @Scheduled(fixedDelay = 15000)
    @Transactional
    public void markStaleRidersOffline() {
        Instant cutoff = Instant.now().minusSeconds(properties.getDispatch().getRiderOfflineSeconds());
        long stale = riderDao.countStaleOnlineRiders(cutoff);
        staleRiderCount.set(stale);
        if (stale > 0) {
            int updated = riderDao.markStaleRidersOffline(cutoff);
            if (updated > 0) {
                log.info("Rider went offline due to heartbeat timeout: count={}", updated);
            }
        }
    }
}
