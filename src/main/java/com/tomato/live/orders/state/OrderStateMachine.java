package com.tomato.live.orders.state;

import com.tomato.live.common.exception.IllegalOrderTransitionException;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.entity.PaymentStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Component
public class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            OrderStatus.PLACED, EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED),
            OrderStatus.ACCEPTED, EnumSet.of(OrderStatus.READY, OrderStatus.CANCELLED),
            OrderStatus.READY, EnumSet.of(OrderStatus.PICKED_UP),
            OrderStatus.PICKED_UP, EnumSet.of(OrderStatus.DELIVERED),
            OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class),
            OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class)
    );

    public void transition(OrderEntity order, OrderStatus targetStatus) {
        OrderStatus current = order.getStatus();
        if (current == targetStatus) {
            throw new IllegalOrderTransitionException("Order is already in status " + targetStatus);
        }

        Set<OrderStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, EnumSet.noneOf(OrderStatus.class));
        if (!allowed.contains(targetStatus)) {
            throw new IllegalOrderTransitionException(
                    "Order cannot transition from " + current + " to " + targetStatus);
        }

        if (targetStatus == OrderStatus.ACCEPTED && order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
            throw new IllegalOrderTransitionException(
                    "Order cannot transition to ACCEPTED until payment_status is SUCCEEDED (current: "
                            + order.getPaymentStatus() + ")");
        }

        Instant now = Instant.now();
        order.setStatus(targetStatus);
        switch (targetStatus) {
            case ACCEPTED -> order.setAcceptedAt(now);
            case READY -> order.setReadyAt(now);
            case PICKED_UP -> order.setPickedUpAt(now);
            case DELIVERED -> order.setDeliveredAt(now);
            case CANCELLED -> order.setCancelledAt(now);
            default -> {}
        }
    }
}
