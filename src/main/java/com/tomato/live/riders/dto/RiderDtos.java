package com.tomato.live.riders.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RiderDtos {

    private RiderDtos() {}

    public record UpdateLocationRequest(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @DecimalMin("0.0") Double accuracyMeters,
            @NotNull Instant recordedAt
    ) {}

    public record LocationUpdateResponse(
            UUID riderId,
            double latitude,
            double longitude,
            Instant recordedAt,
            boolean online
    ) {}

    public record RiderOfferItem(
            UUID offerId,
            UUID orderId
    ) {}

    public record RiderOffersResponse(
            List<RiderOfferItem> offers
    ) {}

    public record AcceptOfferResponse(
            UUID assignmentId,
            UUID orderId,
            UUID riderId,
            String status,
            Instant assignedAt
    ) {}
}
