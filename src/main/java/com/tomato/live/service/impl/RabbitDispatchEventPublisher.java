package com.tomato.live.service.impl;

import com.tomato.live.config.RabbitMqConfig;
import com.tomato.live.dto.OrderReadyEvent;
import com.tomato.live.service.DispatchEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "tomato.infra.mode", havingValue = "full", matchIfMissing = true)
public class RabbitDispatchEventPublisher implements DispatchEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Override
    public void publishOrderReady(OrderReadyEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMqConfig.DISPATCH_EXCHANGE,
                RabbitMqConfig.DISPATCH_READY_ROUTING_KEY,
                event
        );
        log.info("Published OrderReadyEvent to RabbitMQ: orderId={}, eventId={}", event.orderId(), event.eventId());
    }
}
