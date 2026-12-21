package com.tomato.live.dto;

import com.tomato.live.entity.Role;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {}

    public record VerifyActorRequest(@NotNull Boolean approved) {}

    public record AssignRoleRequest(
            @NotNull 
            Role role,  
            String name,
            Double latitude,
            Double longitude,
            Integer capacity
    ) {}

    public record VerificationResponse(
            UUID id,
            String actorType,
            boolean active
    ) {}

    public record AssignRoleResponse(
            UUID userId,
            UUID actorId,
            Role role
    ) {}

    public record PendingActorSummary(
            UUID id,
            UUID userId,
            String name
    ) {}

    public record PendingVerificationsResponse(
            List<PendingActorSummary> restaurants,
            List<PendingActorSummary> riders
    ) {}
}
