package com.tomato.live.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.UUID;

public interface SseTrackingService {
    SseEmitter subscribe(UUID orderId, Object initialStatePayload);
    void publishEvent(UUID orderId, String eventName, Object payload);
    void publishRiderLocation(UUID orderId, UUID riderId, double latitude, double longitude, Integer etaMinutes, Instant recordedAt);
    void sendHeartbeats();
}
