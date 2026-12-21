package com.tomato.live.service.impl;


import com.tomato.live.exception.BadRequestException;
import com.tomato.live.service.RiderLocationService;
import com.tomato.live.exception.ForbiddenException;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.security.AuthenticatedUser;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dao.OfferDao;
import com.tomato.live.entity.DispatchOfferEntity;
import com.tomato.live.dao.OrderDao;
import com.tomato.live.entity.OrderEntity;
import com.tomato.live.dao.RiderDao;
import com.tomato.live.dao.RiderLocationDao;
import com.tomato.live.dto.RiderDtos.LocationUpdateResponse;
import com.tomato.live.dto.RiderDtos.RiderOfferItem;
import com.tomato.live.dto.RiderDtos.RiderOffersResponse;
import com.tomato.live.entity.RiderEntity;
import com.tomato.live.entity.RiderLocationEntity;
import com.tomato.live.service.EtaCalculator;
import com.tomato.live.service.SseTrackingService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RiderLocationServiceImpl implements RiderLocationService {

    private final RiderDao riderDao;
    private final RiderLocationDao riderLocationDao;
    private final OfferDao offerDao;
    private final OrderDao orderDao;
    private final EtaCalculator etaCalculator;
    private final SseTrackingService trackingService;
    private final TomatoProperties properties;

    public RiderLocationServiceImpl(RiderDao riderDao,
                                RiderLocationDao riderLocationDao,
                                OfferDao offerDao,
                                OrderDao orderDao,
                                EtaCalculator etaCalculator,
                                SseTrackingService trackingService,
                                TomatoProperties properties) {
        this.riderDao = riderDao;
        this.riderLocationDao = riderLocationDao;
        this.offerDao = offerDao;
        this.orderDao = orderDao;
        this.etaCalculator = etaCalculator;
        this.trackingService = trackingService;
        this.properties = properties;
    }

    @Transactional
    public LocationUpdateResponse updateLocation(UUID riderId,
                                                 double latitude,
                                                 double longitude,
                                                 Double accuracyMeters,
                                                 Instant recordedAt,
                                                 AuthenticatedUser caller) {
        if (!caller.isAdmin() && (caller.actorId() == null || !caller.actorId().equals(riderId))) {
            throw new ForbiddenException("Rider may only update their own location");
        }
        if (recordedAt.isAfter(Instant.now().plusSeconds(300))) {
            throw new com.tomato.live.exception.BadRequestException(
                    "INVALID_TIMESTAMP", "recorded_at cannot be more than 5 minutes in the future");
        }

        RiderEntity rider = riderDao.findById(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("RIDER_NOT_FOUND", "Rider not found"));

        if (!rider.isActive()) {
            throw new ForbiddenException("Rider account is pending admin verification or suspended");
        }

        // Ignore out-of-order older GPS packets so rider coordinates never regress
        if (rider.getLastSeenAt() != null && recordedAt.isBefore(rider.getLastSeenAt())) {
            return new LocationUpdateResponse(
                    riderId,
                    rider.getCurrentLatitude() != null ? rider.getCurrentLatitude() : latitude,
                    rider.getCurrentLongitude() != null ? rider.getCurrentLongitude() : longitude,
                    rider.getLastSeenAt(),
                    rider.isOnline()
            );
        }

        Duration ttl = Duration.ofSeconds(properties.getDispatch().getRiderOfflineSeconds());
        riderLocationDao.saveGeoLocation(riderId, latitude, longitude, accuracyMeters, recordedAt, ttl);

        rider.setOnline(true);
        rider.setLastSeenAt(recordedAt);
        rider.setCurrentLatitude(latitude);
        rider.setCurrentLongitude(longitude);
        riderDao.save(rider);

        persistHistoryAsync(riderId, latitude, longitude, accuracyMeters, recordedAt);

        List<OrderEntity> activeOrders = orderDao.findActiveOrdersByRiderId(riderId);
        for (OrderEntity order : activeOrders) {
            Integer eta = etaCalculator.calculateEtaMinutes(
                    latitude, longitude, recordedAt,
                    order.getDeliveryLatitude(), order.getDeliveryLongitude(),
                    order.getStatus()
            );
            trackingService.publishRiderLocation(order.getId(), riderId, latitude, longitude, eta, recordedAt);
        }

        return new LocationUpdateResponse(riderId, latitude, longitude, recordedAt, true);
    }

    @Transactional(readOnly = true)
    public RiderOffersResponse getOffers(UUID riderId, boolean includeHistorical, AuthenticatedUser caller) {
        if (!caller.isAdmin() && (caller.actorId() == null || !caller.actorId().equals(riderId))) {
            throw new ForbiddenException("Rider may only view their own offers");
        }
        if (includeHistorical && !caller.isAdmin()) {
            throw new ForbiddenException("Only admins may request historical offers");
        }

        List<DispatchOfferEntity> offers = includeHistorical
                ? offerDao.findAllOffersByRiderId(riderId)
                : offerDao.findActiveOffersByRiderId(riderId, Instant.now());

        List<RiderOfferItem> items = offers.stream()
                .map(o -> new RiderOfferItem(o.getId(), o.getOrderId()))
                .toList();
        return new RiderOffersResponse(items);
    }

    @Async
    public void persistHistoryAsync(UUID riderId, double latitude, double longitude, Double accuracyMeters, Instant recordedAt) {
        RiderLocationEntity entity = new RiderLocationEntity();
        entity.setRiderId(riderId);
        entity.setLatitude(latitude);
        entity.setLongitude(longitude);
        entity.setAccuracyMeters(accuracyMeters);
        entity.setRecordedAt(recordedAt);
        riderLocationDao.saveHistory(entity);
    }
}
