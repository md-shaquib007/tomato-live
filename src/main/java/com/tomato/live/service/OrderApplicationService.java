package com.tomato.live.service;

import com.tomato.live.dto.OrderDtos.CreateOrderRequest;
import com.tomato.live.dto.OrderDtos.CreateOrderResponse;
import com.tomato.live.dto.OrderDtos.OrderDetailResponse;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.security.AuthenticatedUser;

import java.util.UUID;

public interface OrderApplicationService {
    CreateOrderResponse createOrder(CreateOrderRequest request, String idempotencyKey, AuthenticatedUser caller);
    OrderDetailResponse updateOrderStatus(UUID orderId, OrderStatus targetStatus, AuthenticatedUser caller);
    OrderDetailResponse getOrder(UUID orderId, AuthenticatedUser caller);
}
