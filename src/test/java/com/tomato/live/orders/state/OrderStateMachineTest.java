package com.tomato.live.orders.state;

import com.tomato.live.common.exception.IllegalOrderTransitionException;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.entity.PaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStateMachineTest {

    private OrderStateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new OrderStateMachine();
    }

    @Test
    void placedToAcceptedSucceedsAfterPayment() {
        OrderEntity order = newOrder(OrderStatus.PLACED, PaymentStatus.SUCCEEDED);
        stateMachine.transition(order, OrderStatus.ACCEPTED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(order.getAcceptedAt()).isNotNull();
    }

    @Test
    void placedToReadyFails() {
        OrderEntity order = newOrder(OrderStatus.PLACED, PaymentStatus.SUCCEEDED);
        assertThatThrownBy(() -> stateMachine.transition(order, OrderStatus.READY))
                .isInstanceOf(IllegalOrderTransitionException.class);
    }

    @Test
    void acceptedToReadySucceeds() {
        OrderEntity order = newOrder(OrderStatus.ACCEPTED, PaymentStatus.SUCCEEDED);
        stateMachine.transition(order, OrderStatus.READY);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(order.getReadyAt()).isNotNull();
    }

    @Test
    void readyToPickedUpSucceeds() {
        OrderEntity order = newOrder(OrderStatus.READY, PaymentStatus.SUCCEEDED);
        stateMachine.transition(order, OrderStatus.PICKED_UP);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PICKED_UP);
        assertThat(order.getPickedUpAt()).isNotNull();
    }

    @Test
    void pickedUpToDeliveredSucceeds() {
        OrderEntity order = newOrder(OrderStatus.PICKED_UP, PaymentStatus.SUCCEEDED);
        stateMachine.transition(order, OrderStatus.DELIVERED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.getDeliveredAt()).isNotNull();
    }

    @Test
    void deliveredToCancelledFails() {
        OrderEntity order = newOrder(OrderStatus.DELIVERED, PaymentStatus.SUCCEEDED);
        assertThatThrownBy(() -> stateMachine.transition(order, OrderStatus.CANCELLED))
                .isInstanceOf(IllegalOrderTransitionException.class);
    }

    @Test
    void paymentPendingPreventsAccepted() {
        OrderEntity order = newOrder(OrderStatus.PLACED, PaymentStatus.PENDING);
        assertThatThrownBy(() -> stateMachine.transition(order, OrderStatus.ACCEPTED))
                .isInstanceOf(IllegalOrderTransitionException.class)
                .hasMessageContaining("payment_status");
    }

    private OrderEntity newOrder(OrderStatus status, PaymentStatus paymentStatus) {
        OrderEntity order = new OrderEntity();
        order.setStatus(status);
        order.setPaymentStatus(paymentStatus);
        return order;
    }
}
