package com.tomato.live.service.impl;


import com.tomato.live.service.SseTrackingService;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class SseTrackingServiceImpl implements SseTrackingService {

    private static final Logger log = LoggerFactory.getLogger(SseTrackingServiceImpl.class);

    private final Map<UUID, List<SseEmitter>> emittersByOrder = new ConcurrentHashMap<>();
    private final AtomicInteger activeConnections = new AtomicInteger(0);

    public SseTrackingServiceImpl(MeterRegistry meterRegistry) {
        Gauge.builder("tomato.sse.active_connections", activeConnections, AtomicInteger::get)
                .description("Number of active SSE tracking connections")
                .register(meterRegistry);
    }

    public SseEmitter subscribe(UUID orderId, Object initialStatePayload) {
        SseEmitter emitter = new SseEmitter(0L);
        emittersByOrder.computeIfAbsent(orderId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        activeConnections.incrementAndGet();

        emitter.onCompletion(() -> removeEmitter(orderId, emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            removeEmitter(orderId, emitter);
        });
        emitter.onError(ex -> removeEmitter(orderId, emitter));

        sendToEmitter(orderId, emitter, "order-status", initialStatePayload);
        return emitter;
    }

    public void publishEvent(UUID orderId, String eventName, Object payload) {
        List<SseEmitter> emitters = emittersByOrder.get(orderId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            sendToEmitter(orderId, emitter, eventName, payload);
        }
    }

    public void publishRiderLocation(UUID orderId,
                                     UUID riderId,
                                     double latitude,
                                     double longitude,
                                     Integer etaMinutes,
                                     Instant recordedAt) {
        Map<String, Object> locationPayload = new java.util.LinkedHashMap<>();
        locationPayload.put("order_id", orderId);
        locationPayload.put("rider_id", riderId);
        locationPayload.put("latitude", latitude);
        locationPayload.put("longitude", longitude);
        locationPayload.put("eta_minutes", etaMinutes);
        locationPayload.put("recorded_at", recordedAt);
        publishEvent(orderId, "rider-location", locationPayload);

        if (etaMinutes != null) {
            Map<String, Object> etaPayload = new java.util.LinkedHashMap<>();
            etaPayload.put("order_id", orderId);
            etaPayload.put("eta_minutes", etaMinutes);
            etaPayload.put("recorded_at", recordedAt);
            publishEvent(orderId, "eta-update", etaPayload);
        }
    }

    @Scheduled(fixedRate = 15000)
    public void sendHeartbeats() {
        emittersByOrder.forEach((orderId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().comment("heartbeat"));
                } catch (IOException | IllegalStateException ex) {
                    emitter.complete();
                    removeEmitter(orderId, emitter);
                }
            }
        });
    }

    private void sendToEmitter(UUID orderId, SseEmitter emitter, String eventName, Object payload) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(payload));
        } catch (IOException | IllegalStateException ex) {
            log.debug("Removing disconnected SSE emitter for order {}: {}", orderId, ex.getMessage());
            emitter.complete();
            removeEmitter(orderId, emitter);
        }
    }

    private void removeEmitter(UUID orderId, SseEmitter emitter) {
        List<SseEmitter> list = emittersByOrder.get(orderId);
        if (list != null && list.remove(emitter)) {
            activeConnections.decrementAndGet();
            if (list.isEmpty()) {
                emittersByOrder.remove(orderId, list);
            }
        }
    }
}
