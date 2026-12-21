package com.tomato.live.tracking.service;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.orders.entity.OrderStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Component
public class EtaCalculator {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private final TomatoProperties properties;
    private final Clock clock;

    @Autowired
    public EtaCalculator(TomatoProperties properties) {
        this(properties, Clock.systemUTC());
    }

    public EtaCalculator(TomatoProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public Integer calculateEtaMinutes(Double riderLat,
                                       Double riderLng,
                                       Instant locationRecordedAt,
                                       double deliveryLat,
                                       double deliveryLng,
                                       OrderStatus orderStatus) {
        if (riderLat == null || riderLng == null || locationRecordedAt == null) {
            return null;
        }
        if (orderStatus == OrderStatus.DELIVERED || orderStatus == OrderStatus.CANCELLED) {
            return 0;
        }

        double distanceMeters = haversineMeters(riderLat, riderLng, deliveryLat, deliveryLng);
        double speedMetersPerMinute = (properties.getDispatch().getAverageRiderSpeedKmh() * 1000.0) / 60.0;
        if (speedMetersPerMinute <= 0) {
            speedMetersPerMinute = (25.0 * 1000.0) / 60.0;
        }

        int travelMinutes = (int) Math.ceil(distanceMeters / speedMetersPerMinute);
        if (distanceMeters > 0 && travelMinutes < 1) {
            travelMinutes = 1;
        }

        int prepBuffer = (orderStatus != OrderStatus.PICKED_UP)
                ? properties.getDispatch().getPrepBufferMinutes()
                : 0;

        long ageSeconds = Duration.between(locationRecordedAt, Instant.now(clock)).getSeconds();
        int staleBuffer = (ageSeconds > properties.getDispatch().getStaleLocationSeconds())
                ? properties.getDispatch().getStaleLocationBufferMinutes()
                : 0;

        return travelMinutes + prepBuffer + staleBuffer;
    }

    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }
}
