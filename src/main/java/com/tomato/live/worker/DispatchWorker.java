package com.tomato.live.worker;



import lombok.RequiredArgsConstructor;import lombok.extern.slf4j.Slf4j;import com.tomato.live.config.RabbitMqConfig;
import com.tomato.live.dto.OrderReadyEvent;
import com.tomato.live.service.DispatchService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "tomato.infra.mode", havingValue = "full", matchIfMissing = true)
public class DispatchWorker {
    private final DispatchService dispatchService;
    @RabbitListener(queues = RabbitMqConfig.DISPATCH_READY_QUEUE)
    public void handleOrderReady(OrderReadyEvent event) {
        log.info("Dispatch worker received OrderReadyEvent: orderId={}, eventId={}", event.orderId(), event.eventId());
        dispatchService.dispatchOrder(event.orderId());
    }
}
