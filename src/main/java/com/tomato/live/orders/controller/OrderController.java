package com.tomato.live.orders.controller;

import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.orders.dto.OrderDtos.CreateOrderRequest;
import com.tomato.live.orders.dto.OrderDtos.CreateOrderResponse;
import com.tomato.live.orders.dto.OrderDtos.OrderDetailResponse;
import com.tomato.live.orders.dto.OrderDtos.UpdateOrderStatusRequest;
import com.tomato.live.orders.service.OrderApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@Validated
@Tag(name = "Orders", description = "Order creation, status transitions, and retrieval")
public class OrderController {

    private final OrderApplicationService orderService;

    public OrderController(OrderApplicationService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Create a new order with Idempotency-Key")
    public ResponseEntity<CreateOrderResponse> createOrder(
            @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        CreateOrderResponse response = orderService.createOrder(request, idempotencyKey, caller);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{id}/status")
    @Operation(summary = "Transition order status")
    public ResponseEntity<OrderDetailResponse> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateOrderStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(orderService.updateOrderStatus(id, request.status(), caller));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order details including ETA and latest rider location")
    public ResponseEntity<OrderDetailResponse> getOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(orderService.getOrder(id, caller));
    }
}
