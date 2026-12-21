package com.tomato.live.orders.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.customers.dao.CustomerDao;
import com.tomato.live.customers.entity.CustomerEntity;
import com.tomato.live.dispatch.dao.AssignmentDao;
import com.tomato.live.dispatch.dao.OutboxEventDao;
import com.tomato.live.dispatch.entity.AssignmentStatus;
import com.tomato.live.dispatch.entity.OutboxEventEntity;
import com.tomato.live.dispatch.queue.DispatchEventPublisher;
import com.tomato.live.dispatch.queue.OrderReadyEvent;
import com.tomato.live.orders.dao.OrderDao;
import com.tomato.live.orders.dto.OrderDtos.CreateOrderRequest;
import com.tomato.live.orders.dto.OrderDtos.CreateOrderResponse;
import com.tomato.live.orders.dto.OrderDtos.LatestLocationDto;
import com.tomato.live.orders.dto.OrderDtos.OrderDetailResponse;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderItemEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.entity.PaymentStatus;
import com.tomato.live.orders.service.OrderTotalCalculator.CalculatedLineItem;
import com.tomato.live.orders.service.OrderTotalCalculator.CalculatedTotals;
import com.tomato.live.orders.service.OrderTotalCalculator.LineItemInput;
import com.tomato.live.orders.state.OrderStateMachine;
import com.tomato.live.restaurants.dao.RestaurantDao;
import com.tomato.live.restaurants.entity.RestaurantEntity;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.dao.RiderLocationDao;
import com.tomato.live.riders.dao.RiderLocationDao.LocationSnapshot;
import com.tomato.live.tracking.service.EtaCalculator;
import com.tomato.live.tracking.service.SseTrackingService;
import com.tomato.live.users.entity.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderApplicationService {

    private static final Logger log = LoggerFactory.getLogger(OrderApplicationService.class);

    private final OrderDao orderDao;
    private final CustomerDao customerDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final RiderLocationDao riderLocationDao;
    private final AssignmentDao assignmentDao;
    private final OutboxEventDao outboxEventDao;
    private final OrderTotalCalculator totalCalculator;
    private final OrderStateMachine stateMachine;
    private final DispatchEventPublisher dispatchEventPublisher;
    private final EtaCalculator etaCalculator;
    private final SseTrackingService trackingService;
    private final ObjectMapper objectMapper;

    public OrderApplicationService(OrderDao orderDao,
                                   CustomerDao customerDao,
                                   RestaurantDao restaurantDao,
                                   RiderDao riderDao,
                                   RiderLocationDao riderLocationDao,
                                   AssignmentDao assignmentDao,
                                   OutboxEventDao outboxEventDao,
                                   OrderTotalCalculator totalCalculator,
                                   OrderStateMachine stateMachine,
                                   DispatchEventPublisher dispatchEventPublisher,
                                   EtaCalculator etaCalculator,
                                   SseTrackingService trackingService,
                                   ObjectMapper objectMapper) {
        this.orderDao = orderDao;
        this.customerDao = customerDao;
        this.restaurantDao = restaurantDao;
        this.riderDao = riderDao;
        this.riderLocationDao = riderLocationDao;
        this.assignmentDao = assignmentDao;
        this.outboxEventDao = outboxEventDao;
        this.totalCalculator = totalCalculator;
        this.stateMachine = stateMachine;
        this.dispatchEventPublisher = dispatchEventPublisher;
        this.etaCalculator = etaCalculator;
        this.trackingService = trackingService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CreateOrderResponse createOrder(CreateOrderRequest request, String idempotencyKey, AuthenticatedUser caller) {
        if (caller.role() != Role.CUSTOMER) {
            throw new ForbiddenException("Only customers can create orders");
        }
        CustomerEntity customer = customerDao.findByUserId(caller.userId())
                .orElseThrow(() -> new ResourceNotFoundException("CUSTOMER_NOT_FOUND", "Customer profile not found"));

        Optional<OrderEntity> existing = orderDao.findByCustomerIdAndIdempotencyKey(customer.getId(), idempotencyKey);
        if (existing.isPresent()) {
            OrderEntity o = existing.get();
            if (!o.getRestaurantId().equals(request.restaurantId())) {
                throw new com.tomato.live.common.exception.ConflictException(
                        "IDEMPOTENCY_KEY_REUSED",
                        "Idempotency-Key was already used for a different order");
            }
            return new CreateOrderResponse(o.getId(), o.getStatus(), o.getTotal(), o.getPaymentStatus());
        }

        RestaurantEntity restaurant = restaurantDao.findById(request.restaurantId())
                .orElseThrow(() -> new ResourceNotFoundException("RESTAURANT_NOT_FOUND", "Restaurant not found"));
        if (!restaurant.isActive()) {
            throw new ForbiddenException("Restaurant is currently inactive");
        }

        List<LineItemInput> inputs = request.items().stream()
                .map(i -> new LineItemInput(i.name(), i.quantity(), i.unitPrice()))
                .toList();
        CalculatedTotals totals = totalCalculator.calculate(inputs);

        OrderEntity order = new OrderEntity();
        order.setCustomerId(customer.getId());
        order.setRestaurantId(restaurant.getId());
        order.setIdempotencyKey(idempotencyKey);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setSubtotal(totals.subtotal());
        order.setDeliveryFee(totals.deliveryFee());
        order.setTotal(totals.total());
        order.setDeliveryLine1(request.deliveryAddress().line1());
        order.setDeliveryLatitude(request.deliveryAddress().latitude());
        order.setDeliveryLongitude(request.deliveryAddress().longitude());

        for (CalculatedLineItem item : totals.items()) {
            OrderItemEntity entity = new OrderItemEntity();
            entity.setName(item.name());
            entity.setQuantity(item.quantity());
            entity.setUnitPrice(item.unitPrice());
            entity.setTotalPrice(item.totalPrice());
            order.addItem(entity);
        }

        try {
            order = orderDao.save(order);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            OrderEntity concurrent = orderDao.findByCustomerIdAndIdempotencyKey(customer.getId(), idempotencyKey)
                    .orElseThrow(() -> ex);
            return new CreateOrderResponse(concurrent.getId(), concurrent.getStatus(), concurrent.getTotal(), concurrent.getPaymentStatus());
        }
        log.info("Order created: orderId={}, customerId={}, restaurantId={}, total={}",
                order.getId(), customer.getId(), restaurant.getId(), order.getTotal());

        return new CreateOrderResponse(order.getId(), order.getStatus(), order.getTotal(), order.getPaymentStatus());
    }

    @Transactional
    public OrderDetailResponse updateOrderStatus(UUID orderId, OrderStatus targetStatus, AuthenticatedUser caller) {
        OrderEntity order = orderDao.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        authorizeStatusTransition(order, targetStatus, caller);
        stateMachine.transition(order, targetStatus);
        order = orderDao.save(order);

        if ((targetStatus == OrderStatus.DELIVERED || targetStatus == OrderStatus.CANCELLED)
                && order.getAssignedRiderId() != null) {
            releaseRiderAssignment(order.getId(), order.getAssignedRiderId());
        }

        if (targetStatus == OrderStatus.READY) {
            log.info("Order marked READY: orderId={}", order.getId());
            OrderReadyEvent readyEvent = new OrderReadyEvent(UUID.randomUUID(), order.getId(), order.getReadyAt());
            saveOutboxEvent(order.getId(), readyEvent);
            publishAfterCommit(() -> dispatchEventPublisher.publishOrderReady(readyEvent));
        }

        OrderEntity finalOrder = order;
        publishAfterCommit(() -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("order_id", finalOrder.getId());
            payload.put("status", finalOrder.getStatus().name());
            payload.put("payment_status", finalOrder.getPaymentStatus().name());
            payload.put("assigned_rider_id", finalOrder.getAssignedRiderId());
            payload.put("timestamp", Instant.now());
            trackingService.publishEvent(finalOrder.getId(), "order-status", payload);
        });

        return toDetailResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderDetailResponse getOrder(UUID orderId, AuthenticatedUser caller) {
        OrderEntity order = orderDao.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));
        authorizeRead(order, caller);
        return toDetailResponse(order);
    }

    private void authorizeRead(OrderEntity order, AuthenticatedUser caller) {
        if (caller.isAdmin()) {
            return;
        }
        boolean authorized = switch (caller.role()) {
            case CUSTOMER -> order.getCustomerId().equals(caller.actorId());
            case RESTAURANT -> order.getRestaurantId().equals(caller.actorId());
            case RIDER -> order.getAssignedRiderId() != null && order.getAssignedRiderId().equals(caller.actorId());
            case ADMIN -> true;
        };
        if (!authorized) {
            throw new ForbiddenException("You do not have access to this order");
        }
    }

    private void authorizeStatusTransition(OrderEntity order, OrderStatus targetStatus, AuthenticatedUser caller) {
        if (caller.isAdmin()) {
            log.info("Admin override status transition: orderId={}, targetStatus={}, adminUserId={}",
                    order.getId(), targetStatus, caller.userId());
            return;
        }
        switch (caller.role()) {
            case RESTAURANT -> {
                if (!order.getRestaurantId().equals(caller.actorId())) {
                    throw new ForbiddenException("Restaurant cannot update an unrelated order");
                }
                RestaurantEntity rest = restaurantDao.findById(order.getRestaurantId())
                        .orElseThrow(() -> new ResourceNotFoundException("RESTAURANT_NOT_FOUND", "Restaurant not found"));
                if (!rest.isActive()) {
                    throw new ForbiddenException("Restaurant account is pending admin verification or suspended");
                }
                if (targetStatus != OrderStatus.ACCEPTED && targetStatus != OrderStatus.READY) {
                    throw new ForbiddenException("Restaurant may only transition orders to ACCEPTED or READY");
                }
            }
            case RIDER -> {
                if (order.getAssignedRiderId() == null || !order.getAssignedRiderId().equals(caller.actorId())) {
                    throw new ForbiddenException("Rider may only update their assigned order");
                }
                var rider = riderDao.findById(caller.actorId())
                        .orElseThrow(() -> new ResourceNotFoundException("RIDER_NOT_FOUND", "Rider not found"));
                if (!rider.isActive()) {
                    throw new ForbiddenException("Rider account is pending admin verification or suspended");
                }
                if (targetStatus != OrderStatus.PICKED_UP && targetStatus != OrderStatus.DELIVERED) {
                    throw new ForbiddenException("Rider may only transition orders to PICKED_UP or DELIVERED");
                }
            }
            case CUSTOMER -> {
                if (!order.getCustomerId().equals(caller.actorId())) {
                    throw new ForbiddenException("Customer cannot update another customer's order");
                }
                if (targetStatus != OrderStatus.CANCELLED) {
                    throw new ForbiddenException("Customer may only request cancellation");
                }
            }
            case ADMIN -> {}
        }
    }

    private void releaseRiderAssignment(UUID orderId, UUID riderId) {
        assignmentDao.findActiveByOrderId(orderId).ifPresent(assignment -> {
            assignment.setStatus(AssignmentStatus.COMPLETED);
            assignment.setReleasedAt(Instant.now());
            assignmentDao.save(assignment);
        });
        riderDao.findByIdForUpdate(riderId).ifPresent(rider -> {
            rider.setCurrentLoad(Math.max(0, rider.getCurrentLoad() - 1));
            riderDao.save(rider);
        });
    }

    private void saveOutboxEvent(UUID orderId, OrderReadyEvent event) {
        try {
            OutboxEventEntity outbox = new OutboxEventEntity();
            outbox.setAggregateType("ORDER");
            outbox.setAggregateId(orderId);
            outbox.setEventType("ORDER_READY");
            outbox.setPayload(objectMapper.writeValueAsString(event));
            outbox.setPublished(false);
            outboxEventDao.save(outbox);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox event", e);
        }
    }

    private void publishAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private OrderDetailResponse toDetailResponse(OrderEntity order) {
        LatestLocationDto latestLocation = null;
        Integer etaMinutes = null;

        if (order.getAssignedRiderId() != null) {
            Optional<LocationSnapshot> snapshot = riderLocationDao.getLatestLocation(order.getAssignedRiderId());
            if (snapshot.isPresent()) {
                LocationSnapshot loc = snapshot.get();
                latestLocation = new LatestLocationDto(loc.latitude(), loc.longitude(), loc.recordedAt());
                etaMinutes = etaCalculator.calculateEtaMinutes(
                        loc.latitude(),
                        loc.longitude(),
                        loc.recordedAt(),
                        order.getDeliveryLatitude(),
                        order.getDeliveryLongitude(),
                        order.getStatus()
                );
            }
        }

        return new OrderDetailResponse(
                order.getId(),
                order.getStatus(),
                order.getTotal(),
                order.getPaymentStatus(),
                order.getRestaurantId(),
                order.getCustomerId(),
                order.getAssignedRiderId(),
                etaMinutes,
                latestLocation
        );
    }
}
