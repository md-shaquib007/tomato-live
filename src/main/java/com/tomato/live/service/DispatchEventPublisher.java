package com.tomato.live.service;


import com.tomato.live.dto.OrderReadyEvent;
import com.tomato.live.config.RabbitMqConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class DispatchEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(DispatchEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public DispatchEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishOrderReady(OrderReadyEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMqConfig.DISPATCH_EXCHANGE,
                RabbitMqConfig.DISPATCH_READY_ROUTING_KEY,
                event
        );
        log.info("Published OrderReadyEvent to RabbitMQ: orderId={}, eventId={}", event.orderId(), event.eventId());
    }
}
