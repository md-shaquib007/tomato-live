package com.tomato.live.service.impl;

import com.tomato.live.dto.OrderReadyEvent;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.service.DispatchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * In-process @Async dispatch publisher for single-database free-tier deployments
 * where RabbitMQ is not provisioned (TOMATO_INFRA_MODE=db-only).
 */
@Component
@Slf4j
@ConditionalOnProperty(name = "tomato.infra.mode", havingValue = "db-only")
public class AsyncDbDispatchEventPublisher implements DispatchEventPublisher {

    private final DispatchService dispatchService;

    public AsyncDbDispatchEventPublisher(@Lazy DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @Override
    @Async
    public void publishOrderReady(OrderReadyEvent event) {
        log.info("Dispatching OrderReadyEvent asynchronously (db-only mode): orderId={}, eventId={}",
                event.orderId(), event.eventId());
        dispatchService.dispatchOrder(event.orderId());
    }
}
