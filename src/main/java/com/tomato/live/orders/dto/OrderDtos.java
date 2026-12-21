package com.tomato.live.orders.dto;

import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.entity.PaymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {}

    public record OrderItemRequest(
            @NotBlank String name,
            @Positive int quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice
    ) {}

    public record DeliveryAddressRequest(
            @NotBlank String line1,
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude
    ) {}

    public record CreateOrderRequest(
            @NotNull UUID restaurantId,
            @NotEmpty @Valid List<OrderItemRequest> items,
            @NotNull @Valid DeliveryAddressRequest deliveryAddress
    ) {}

    public record CreateOrderResponse(
            UUID id,
            OrderStatus status,
            BigDecimal total,
            PaymentStatus paymentStatus
    ) {}

    public record UpdateOrderStatusRequest(
            @NotNull OrderStatus status
    ) {}

    public record LatestLocationDto(
            double latitude,
            double longitude,
            Instant recordedAt
    ) {}

    public record OrderDetailResponse(
            UUID id,
            OrderStatus status,
            BigDecimal total,
            PaymentStatus paymentStatus,
            UUID restaurantId,
            UUID customerId,
            UUID assignedRiderId,
            Integer etaMinutes,
            LatestLocationDto latestLocation
    ) {}
}
