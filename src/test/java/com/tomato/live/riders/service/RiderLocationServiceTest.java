package com.tomato.live.riders.service;

import com.tomato.live.common.exception.BadRequestException;
import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.orders.dao.OrderDao;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.dao.RiderLocationDao;
import com.tomato.live.riders.dto.RiderDtos.LocationUpdateResponse;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.tracking.service.EtaCalculator;
import com.tomato.live.tracking.service.SseTrackingService;
import com.tomato.live.users.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RiderLocationServiceTest {

    @Mock private RiderDao riderDao;
    @Mock private RiderLocationDao riderLocationDao;
    @Mock private OfferDao offerDao;
    @Mock private OrderDao orderDao;
    @Mock private SseTrackingService trackingService;

    private RiderLocationService service;

    @BeforeEach
    void setUp() {
        TomatoProperties props = new TomatoProperties();
        service = new RiderLocationService(
                riderDao, riderLocationDao, offerDao, orderDao,
                new EtaCalculator(props), trackingService, props
        );
    }

    @Test
    void rejectsFutureTimestampBeyondFiveMinutes() {
        UUID riderId = UUID.randomUUID();
        AuthenticatedUser caller = new AuthenticatedUser(UUID.randomUUID(), "r@t.com", Role.RIDER, riderId);

        assertThatThrownBy(() -> service.updateLocation(
                riderId, 12.97, 77.59, 5.0, Instant.now().plusSeconds(600), caller))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void ignoresOutOfOrderOlderGpsPing() {
        UUID riderId = UUID.randomUUID();
        Instant latest = Instant.now().minusSeconds(10);
        Instant older = latest.minusSeconds(30);

        RiderEntity rider = new RiderEntity();
        rider.setId(riderId);
        rider.setActive(true);
        rider.setOnline(true);
        rider.setLastSeenAt(latest);
        rider.setCurrentLatitude(12.98);
        rider.setCurrentLongitude(77.60);

        when(riderDao.findById(riderId)).thenReturn(Optional.of(rider));

        AuthenticatedUser caller = new AuthenticatedUser(UUID.randomUUID(), "r@t.com", Role.RIDER, riderId);
        LocationUpdateResponse resp = service.updateLocation(riderId, 12.95, 77.55, 5.0, older, caller);

        assertThat(resp.latitude()).isEqualTo(12.98);
        assertThat(resp.longitude()).isEqualTo(77.60);
        verify(riderLocationDao, never()).saveGeoLocation(any(), any(Double.class), any(Double.class), any(), any(), any());
        verify(riderDao, never()).save(any());
    }

    @Test
    void updatesGeoAndSnapshotForNewerPing() {
        UUID riderId = UUID.randomUUID();
        Instant now = Instant.now();

        RiderEntity rider = new RiderEntity();
        rider.setId(riderId);
        rider.setActive(true);
        rider.setOnline(false);

        when(riderDao.findById(riderId)).thenReturn(Optional.of(rider));
        when(orderDao.findActiveOrdersByRiderId(riderId)).thenReturn(List.of());

        AuthenticatedUser caller = new AuthenticatedUser(UUID.randomUUID(), "r@t.com", Role.RIDER, riderId);
        LocationUpdateResponse resp = service.updateLocation(riderId, 12.9721, 77.5950, 8.0, now, caller);

        assertThat(resp.online()).isTrue();
        assertThat(resp.latitude()).isEqualTo(12.9721);
        verify(riderLocationDao).saveGeoLocation(any(), any(Double.class), any(Double.class), any(), any(), any());
        verify(riderDao).save(rider);
    }
}
