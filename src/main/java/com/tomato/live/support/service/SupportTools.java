package com.tomato.live.support.service;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.dispatch.entity.DispatchOfferEntity;
import com.tomato.live.dispatch.entity.OfferStatus;
import com.tomato.live.orders.dao.OrderDao;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.entity.PaymentStatus;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.dao.RiderLocationDao;
import com.tomato.live.riders.dao.RiderLocationDao.LocationSnapshot;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.tracking.service.EtaCalculator;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class SupportTools {

    private final OrderDao orderDao;
    private final RiderDao riderDao;
    private final RiderLocationDao riderLocationDao;
    private final OfferDao offerDao;
    private final EtaCalculator etaCalculator;
    private final TomatoProperties properties;

    public SupportTools(OrderDao orderDao,
                        RiderDao riderDao,
                        RiderLocationDao riderLocationDao,
                        OfferDao offerDao,
                        EtaCalculator etaCalculator,
                        TomatoProperties properties) {
        this.orderDao = orderDao;
        this.riderDao = riderDao;
        this.riderLocationDao = riderLocationDao;
        this.offerDao = offerDao;
        this.etaCalculator = etaCalculator;
        this.properties = properties;
    }

    public Optional<OrderEntity> get_order_status(UUID orderId) {
        return orderDao.findById(orderId);
    }

    public Optional<LocationSnapshot> get_latest_rider_location(UUID orderId) {
        Optional<OrderEntity> order = orderDao.findById(orderId);
        if (order.isEmpty() || order.get().getAssignedRiderId() == null) {
            return Optional.empty();
        }
        return riderLocationDao.getLatestLocation(order.get().getAssignedRiderId());
    }

    public Integer calculate_order_eta(UUID orderId) {
        Optional<OrderEntity> orderOpt = orderDao.findById(orderId);
        if (orderOpt.isEmpty() || orderOpt.get().getAssignedRiderId() == null) {
            return null;
        }
        OrderEntity order = orderOpt.get();
        Optional<LocationSnapshot> locOpt = riderLocationDao.getLatestLocation(order.getAssignedRiderId());
        if (locOpt.isEmpty()) {
            return null;
        }
        LocationSnapshot loc = locOpt.get();
        return etaCalculator.calculateEtaMinutes(
                loc.latitude(), loc.longitude(), loc.recordedAt(),
                order.getDeliveryLatitude(), order.getDeliveryLongitude(),
                order.getStatus()
        );
    }

    public String classify_delay_reason(UUID orderId) {
        Optional<OrderEntity> orderOpt = orderDao.findById(orderId);
        if (orderOpt.isEmpty()) {
            return "unknown";
        }
        OrderEntity order = orderOpt.get();
        Instant now = Instant.now();

        if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
            return "payment pending";
        }
        if (order.getStatus() == OrderStatus.PLACED || order.getStatus() == OrderStatus.ACCEPTED) {
            Instant ref = order.getAcceptedAt() != null ? order.getAcceptedAt() : order.getCreatedAt();
            if (Duration.between(ref, now).toMinutes() >= 15) {
                return "restaurant preparation delay";
            }
            return "restaurant preparation delay";
        }
        if (order.getStatus() == OrderStatus.READY && order.getAssignedRiderId() == null) {
            List<DispatchOfferEntity> offers = offerDao.findByOrderId(orderId);
            boolean anyExpired = offers.stream().anyMatch(o -> o.getStatus() == OfferStatus.EXPIRED);
            if (anyExpired) {
                return "dispatch offer expired";
            }
            return "no rider available";
        }
        if (order.getAssignedRiderId() != null) {
            RiderEntity rider = riderDao.findById(order.getAssignedRiderId()).orElse(null);
            if (rider == null || !rider.isOnline() || rider.getLastSeenAt() == null
                    || rider.getLastSeenAt().isBefore(now.minusSeconds(properties.getDispatch().getRiderOfflineSeconds()))) {
                return "rider inactive";
            }
            Optional<LocationSnapshot> loc = riderLocationDao.getLatestLocation(order.getAssignedRiderId());
            if (loc.isEmpty() || loc.get().recordedAt().isBefore(now.minusSeconds(properties.getDispatch().getStaleLocationSeconds()))) {
                return "traffic/location stale";
            }
        }
        return "unknown";
    }
}
