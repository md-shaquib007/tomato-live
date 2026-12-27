package com.tomato.live.service;

import com.tomato.live.dto.OrderReadyEvent;

public interface DispatchEventPublisher {
    void publishOrderReady(OrderReadyEvent event);
}
