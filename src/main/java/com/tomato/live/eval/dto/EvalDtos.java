package com.tomato.live.eval.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;
import java.util.UUID;

public final class EvalDtos {

    private EvalDtos() {}

    public record NearLocation(
            @NotNull Double lat,
            @NotNull Double lng
    ) {}

    public record CreateEvalActorsRequest(
            @Min(0) @Max(500) int riders,
            @Min(0) @Max(100) int restaurants,
            @Min(0) @Max(500) int customers,
            @NotNull @Valid NearLocation near,
            @Positive Integer riderCapacity
    ) {}

    public record EvalRider(UUID id, String token, int capacity) {}

    public record EvalRestaurant(UUID id, String token) {}

    public record EvalCustomer(UUID id, String token) {}

    public record CreateEvalActorsResponse(
            List<EvalRider> riders,
            List<EvalRestaurant> restaurants,
            List<EvalCustomer> customers
    ) {}
}
