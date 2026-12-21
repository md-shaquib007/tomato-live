package com.tomato.live.service;

import com.tomato.live.dto.RiderDtos.LocationUpdateResponse;
import com.tomato.live.dto.RiderDtos.RiderOffersResponse;
import com.tomato.live.security.AuthenticatedUser;

import java.time.Instant;
import java.util.UUID;

public interface RiderLocationService {
    LocationUpdateResponse updateLocation(UUID riderId, double latitude, double longitude, Double accuracyMeters, Instant recordedAt, AuthenticatedUser caller);
    RiderOffersResponse getOffers(UUID riderId, boolean includeHistorical, AuthenticatedUser caller);
    void persistHistoryAsync(UUID riderId, double latitude, double longitude, Double accuracyMeters, Instant recordedAt);
}
