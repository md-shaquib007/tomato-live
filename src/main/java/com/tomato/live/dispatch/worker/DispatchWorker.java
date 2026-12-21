package com.tomato.live.dispatch.worker;

import com.tomato.live.config.RabbitMqConfig;
import com.tomato.live.dispatch.queue.OrderReadyEvent;
import com.tomato.live.dispatch.service.DispatchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class DispatchWorker {

    private static final Logger log = LoggerFactory.getLogger(DispatchWorker.class);

    private final DispatchService dispatchService;

    public DispatchWorker(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @RabbitListener(queues = RabbitMqConfig.DISPATCH_READY_QUEUE)
    public void handleOrderReady(OrderReadyEvent event) {
        log.info("Dispatch worker received OrderReadyEvent: orderId={}, eventId={}", event.orderId(), event.eventId());
        dispatchService.dispatchOrder(event.orderId());
    }
}
