package com.tomato.live.dto;

import java.time.Instant;
import java.util.UUID;

public record OrderReadyEvent(
        UUID eventId,
        UUID orderId,
        Instant readyAt
) {
}
