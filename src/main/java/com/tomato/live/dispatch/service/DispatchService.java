package com.tomato.live.dispatch.service;

import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dispatch.dao.AssignmentDao;
import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.dispatch.entity.AssignmentEntity;
import com.tomato.live.dispatch.entity.AssignmentStatus;
import com.tomato.live.dispatch.entity.DispatchOfferEntity;
import com.tomato.live.dispatch.entity.OfferStatus;
import com.tomato.live.dispatch.service.DispatchCandidateSelector.SelectedCandidate;
import com.tomato.live.orders.dao.OrderDao;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.restaurants.dao.RestaurantDao;
import com.tomato.live.restaurants.entity.RestaurantEntity;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.dao.RiderLocationDao;
import com.tomato.live.riders.dao.RiderLocationDao.GeoCandidate;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.tracking.service.SseTrackingService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DispatchService {

    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

    private final OrderDao orderDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final RiderLocationDao riderLocationDao;
    private final OfferDao offerDao;
    private final AssignmentDao assignmentDao;
    private final DispatchCandidateSelector candidateSelector;
    private final SseTrackingService trackingService;
    private final TomatoProperties properties;
    private final MeterRegistry meterRegistry;

    public DispatchService(OrderDao orderDao,
                           RestaurantDao restaurantDao,
                           RiderDao riderDao,
                           RiderLocationDao riderLocationDao,
                           OfferDao offerDao,
                           AssignmentDao assignmentDao,
                           DispatchCandidateSelector candidateSelector,
                           SseTrackingService trackingService,
                           TomatoProperties properties,
                           MeterRegistry meterRegistry) {
        this.orderDao = orderDao;
        this.restaurantDao = restaurantDao;
        this.riderDao = riderDao;
        this.riderLocationDao = riderLocationDao;
        this.offerDao = offerDao;
        this.assignmentDao = assignmentDao;
        this.candidateSelector = candidateSelector;
        this.trackingService = trackingService;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public Optional<DispatchOfferEntity> dispatchOrder(UUID orderId) {
        OrderEntity order = orderDao.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.READY || order.getAssignedRiderId() != null) {
            return Optional.empty();
        }
        if (assignmentDao.existsActiveByOrderId(orderId)) {
            return Optional.empty();
        }

        Instant now = Instant.now();
        Optional<DispatchOfferEntity> existingActive = offerDao.findActiveOfferByOrderId(orderId, now);
        if (existingActive.isPresent()) {
            return existingActive;
        }

        RestaurantEntity restaurant = restaurantDao.findById(order.getRestaurantId())
                .orElseThrow(() -> new ResourceNotFoundException("RESTAURANT_NOT_FOUND", "Restaurant not found"));

        double radiusMeters = properties.getDispatch().getRadiusMeters();
        List<GeoCandidate> geoCandidates = riderLocationDao.findNearbyRiders(
                restaurant.getLatitude(), restaurant.getLongitude(), radiusMeters);

        if (geoCandidates.isEmpty()) {
            log.info("Dispatch started: no nearby riders in Redis GEO for orderId={}", orderId);
            publishDispatchEventAfterCommit(orderId, "NO_RIDER_AVAILABLE", null, null);
            return Optional.empty();
        }

        List<UUID> candidateIds = geoCandidates.stream().map(GeoCandidate::riderId).toList();
        Map<UUID, RiderEntity> ridersById = riderDao.findAllByIdIn(candidateIds).stream()
                .collect(Collectors.toMap(RiderEntity::getId, Function.identity()));

        Set<UUID> triedRiderIds = offerDao.findTriedRiderIdsForOrder(orderId);
        Optional<SelectedCandidate> selected = candidateSelector.selectNearestEligible(
                geoCandidates,
                ridersById,
                triedRiderIds,
                radiusMeters,
                properties.getDispatch().getRiderOfflineSeconds(),
                now
        );

        if (selected.isEmpty()) {
            log.info("Dispatch found no eligible rider for orderId={}", orderId);
            publishDispatchEventAfterCommit(orderId, "NO_RIDER_AVAILABLE", null, null);
            return Optional.empty();
        }

        SelectedCandidate winner = selected.get();
        DispatchOfferEntity offer = new DispatchOfferEntity();
        offer.setOrderId(orderId);
        offer.setRiderId(winner.rider().getId());
        offer.setStatus(OfferStatus.ACTIVE);
        offer.setDistanceMeters(winner.distanceMeters());
        offer.setOfferedAt(now);
        offer.setExpiresAt(now.plusSeconds(properties.getDispatch().getOfferTimeoutSeconds()));
        offer = offerDao.save(offer);

        log.info("Offer created: offerId={}, orderId={}, riderId={}, distanceMeters={}",
                offer.getId(), orderId, winner.rider().getId(), winner.distanceMeters());

        publishDispatchEventAfterCommit(orderId, "OFFER_CREATED", offer.getId(), winner.rider().getId());
        return Optional.of(offer);
    }

    @Transactional
    public AssignmentEntity acceptOffer(UUID riderId, UUID offerId, AuthenticatedUser caller) {
        if (!caller.isAdmin() && (caller.actorId() == null || !caller.actorId().equals(riderId))) {
            throw new ForbiddenException("Rider may only accept their own offers");
        }

        DispatchOfferEntity offerMeta = offerDao.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("OFFER_NOT_FOUND", "Dispatch offer not found"));

        if (!offerMeta.getRiderId().equals(riderId)) {
            throw new ForbiddenException("Offer does not belong to this rider");
        }

        // Lock Order first so all concurrent accept attempts for the same order serialize without deadlocks
        OrderEntity order = orderDao.findByIdForUpdate(offerMeta.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        DispatchOfferEntity offer = offerDao.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("OFFER_NOT_FOUND", "Dispatch offer not found"));

        RiderEntity rider = riderDao.findByIdForUpdate(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("RIDER_NOT_FOUND", "Rider not found"));

        Instant now = Instant.now();

        if (offer.getStatus() != OfferStatus.ACTIVE) {
            throw new ConflictException("OFFER_NOT_ACTIVE", "Offer is no longer active (status: " + offer.getStatus() + ")");
        }
        if (!offer.getExpiresAt().isAfter(now)) {
            offer.setStatus(OfferStatus.EXPIRED);
            offerDao.save(offer);
            throw new ConflictException("OFFER_EXPIRED", "Offer has expired");
        }
        if (order.getStatus() != OrderStatus.READY) {
            throw new ConflictException("ORDER_NOT_READY", "Order is not in READY state");
        }
        if (order.getAssignedRiderId() != null || assignmentDao.existsActiveByOrderId(order.getId())) {
            throw new ConflictException("ORDER_ALREADY_ASSIGNED", "Order has already been assigned to a rider");
        }

        Instant staleCutoff = now.minusSeconds(properties.getDispatch().getRiderOfflineSeconds());
        if (!rider.isActive() || !rider.isOnline() || rider.getLastSeenAt() == null || rider.getLastSeenAt().isBefore(staleCutoff)) {
            throw new ConflictException("RIDER_OFFLINE", "Rider is offline or stale");
        }
        if (!rider.hasAvailableCapacity()) {
            throw new ConflictException("RIDER_CAPACITY_EXCEEDED", "Rider has no available capacity");
        }

        offer.setStatus(OfferStatus.ACCEPTED);
        offer.setAcceptedAt(now);
        offerDao.save(offer);

        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setOrderId(order.getId());
        assignment.setRiderId(riderId);
        assignment.setStatus(AssignmentStatus.ACTIVE);
        assignment.setAssignedAt(now);
        assignment = assignmentDao.save(assignment);

        order.setAssignedRiderId(riderId);
        orderDao.save(order);

        rider.setCurrentLoad(rider.getCurrentLoad() + 1);
        riderDao.save(rider);

        offerDao.cancelOtherActiveOffers(order.getId(), offer.getId());

        meterRegistry.counter("tomato.dispatch.assignment.success").increment();
        if (order.getReadyAt() != null) {
            Timer.builder("tomato.dispatch.latency")
                    .register(meterRegistry)
                    .record(Duration.between(order.getReadyAt(), now));
        }

        log.info("Offer accepted and assignment created: assignmentId={}, offerId={}, orderId={}, riderId={}",
                assignment.getId(), offerId, order.getId(), riderId);

        publishDispatchEventAfterCommit(order.getId(), "RIDER_ASSIGNED", offerId, riderId);
        return assignment;
    }

    private void publishDispatchEventAfterCommit(UUID orderId, String eventType, UUID offerId, UUID riderId) {
        Runnable task = () -> {
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("order_id", orderId);
            payload.put("event", eventType);
            payload.put("offer_id", offerId);
            payload.put("rider_id", riderId);
            payload.put("timestamp", Instant.now());
            trackingService.publishEvent(orderId, "dispatch-update", payload);
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }
}
