package com.tomato.live.security;



import com.tomato.live.service.impl.OrderApplicationServiceImpl;
import com.tomato.live.service.impl.DispatchServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.exception.ForbiddenException;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dao.CustomerDao;
import com.tomato.live.dao.AssignmentDao;
import com.tomato.live.dao.OfferDao;
import com.tomato.live.dao.OutboxEventDao;
import com.tomato.live.entity.DispatchOfferEntity;
import com.tomato.live.entity.OfferStatus;
import com.tomato.live.service.DispatchEventPublisher;
import com.tomato.live.service.DispatchCandidateSelector;
import com.tomato.live.service.DispatchService;
import com.tomato.live.dao.OrderDao;
import com.tomato.live.entity.OrderEntity;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.entity.PaymentStatus;
import com.tomato.live.service.OrderApplicationService;
import com.tomato.live.service.OrderTotalCalculator;
import com.tomato.live.service.OrderStateMachine;
import com.tomato.live.dao.RestaurantDao;
import com.tomato.live.dao.RiderDao;
import com.tomato.live.dao.RiderLocationDao;
import com.tomato.live.service.EtaCalculator;
import com.tomato.live.service.SseTrackingService;
import com.tomato.live.entity.Role;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorizationTest {

    @Mock private OrderDao orderDao;
    @Mock private CustomerDao customerDao;
    @Mock private RestaurantDao restaurantDao;
    @Mock private RiderDao riderDao;
    @Mock private RiderLocationDao riderLocationDao;
    @Mock private OfferDao offerDao;
    @Mock private AssignmentDao assignmentDao;
    @Mock private OutboxEventDao outboxEventDao;
    @Mock private DispatchEventPublisher publisher;
    @Mock private SseTrackingService trackingService;

    private OrderApplicationService orderService;
    private DispatchService dispatchService;

    @BeforeEach
    void setUp() {
        TomatoProperties props = new TomatoProperties();
        EtaCalculator etaCalculator = new EtaCalculator(props);
        orderService = new OrderApplicationServiceImpl(
                orderDao, customerDao, restaurantDao, riderDao, riderLocationDao,
                assignmentDao, offerDao, outboxEventDao, new OrderTotalCalculator(),
                new OrderStateMachine(), publisher, etaCalculator, trackingService, new ObjectMapper()
        );
        dispatchService = new DispatchServiceImpl(
                orderDao, restaurantDao, riderDao, riderLocationDao, offerDao,
                assignmentDao, new DispatchCandidateSelector(), trackingService, props, new SimpleMeterRegistry()
        );
    }

    @Test
    void customerCannotReadAnotherCustomerOrder() {
        UUID orderId = UUID.randomUUID();
        OrderEntity order = sampleOrder(orderId, UUID.randomUUID(), UUID.randomUUID());
        when(orderDao.findById(orderId)).thenReturn(Optional.of(order));

        AuthenticatedUser otherCustomer = new AuthenticatedUser(UUID.randomUUID(), "other@t.com", Role.CUSTOMER, UUID.randomUUID());
        assertThatThrownBy(() -> orderService.getOrder(orderId, otherCustomer))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void riderCannotAcceptAnotherRiderOffer() {
        UUID offerId = UUID.randomUUID();
        UUID ownerRiderId = UUID.randomUUID();
        UUID otherRiderId = UUID.randomUUID();

        DispatchOfferEntity offer = new DispatchOfferEntity();
        offer.setId(offerId);
        offer.setRiderId(ownerRiderId);
        offer.setStatus(OfferStatus.ACTIVE);
        offer.setExpiresAt(Instant.now().plusSeconds(30));

        AuthenticatedUser otherRider = new AuthenticatedUser(UUID.randomUUID(), "r@t.com", Role.RIDER, otherRiderId);
        assertThatThrownBy(() -> dispatchService.acceptOffer(ownerRiderId, offerId, otherRider))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void restaurantCannotUpdateUnrelatedOrder() {
        UUID orderId = UUID.randomUUID();
        OrderEntity order = sampleOrder(orderId, UUID.randomUUID(), UUID.randomUUID());
        when(orderDao.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));

        AuthenticatedUser unrelatedRest = new AuthenticatedUser(UUID.randomUUID(), "rest@t.com", Role.RESTAURANT, UUID.randomUUID());
        assertThatThrownBy(() -> orderService.updateOrderStatus(orderId, OrderStatus.ACCEPTED, unrelatedRest))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void adminCanInspectAllOrders() {
        UUID orderId = UUID.randomUUID();
        OrderEntity order = sampleOrder(orderId, UUID.randomUUID(), UUID.randomUUID());
        when(orderDao.findById(orderId)).thenReturn(Optional.of(order));

        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@t.com", Role.ADMIN, UUID.randomUUID());
        var detail = orderService.getOrder(orderId, admin);
        assertThat(detail.id()).isEqualTo(orderId);
    }

    private OrderEntity sampleOrder(UUID orderId, UUID customerId, UUID restaurantId) {
        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setCustomerId(customerId);
        order.setRestaurantId(restaurantId);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.SUCCEEDED);
        order.setTotal(new BigDecimal("25.00"));
        order.setDeliveryLatitude(12.97);
        order.setDeliveryLongitude(77.59);
        return order;
    }
}
