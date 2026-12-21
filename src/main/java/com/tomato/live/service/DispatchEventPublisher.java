package com.tomato.live.service;




import lombok.RequiredArgsConstructor;import lombok.extern.slf4j.Slf4j;import com.tomato.live.dto.OrderReadyEvent;
import com.tomato.live.config.RabbitMqConfig;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class DispatchEventPublisher {
    private final RabbitTemplate rabbitTemplate;
    public void publishOrderReady(OrderReadyEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMqConfig.DISPATCH_EXCHANGE,
                RabbitMqConfig.DISPATCH_READY_ROUTING_KEY,
                event
        );
        log.info("Published OrderReadyEvent to RabbitMQ: orderId={}, eventId={}", event.orderId(), event.eventId());
    }
}
