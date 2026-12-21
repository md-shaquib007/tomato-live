package com.tomato.live.tracking.controller;

import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.orders.dto.OrderDtos.OrderDetailResponse;
import com.tomato.live.orders.service.OrderApplicationService;
import com.tomato.live.tracking.service.SseTrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Tracking", description = "Real-time SSE order and rider tracking")
public class SseTrackingController {

    private final OrderApplicationService orderService;
    private final SseTrackingService trackingService;

    public SseTrackingController(OrderApplicationService orderService,
                                 SseTrackingService trackingService) {
        this.orderService = orderService;
        this.trackingService = trackingService;
    }

    @GetMapping(value = "/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time SSE tracking events for an order")
    public SseEmitter trackOrder(@PathVariable UUID id,
                                 @AuthenticationPrincipal AuthenticatedUser caller) {
        OrderDetailResponse initial = orderService.getOrder(id, caller);
        return trackingService.subscribe(id, initial);
    }
}
