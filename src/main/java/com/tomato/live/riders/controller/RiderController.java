package com.tomato.live.riders.controller;

import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.dispatch.entity.AssignmentEntity;
import com.tomato.live.dispatch.service.DispatchService;
import com.tomato.live.riders.dto.RiderDtos.AcceptOfferResponse;
import com.tomato.live.riders.dto.RiderDtos.LocationUpdateResponse;
import com.tomato.live.riders.dto.RiderDtos.RiderOffersResponse;
import com.tomato.live.riders.dto.RiderDtos.UpdateLocationRequest;
import com.tomato.live.riders.service.RiderLocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
@Tag(name = "Riders", description = "Rider location updates, offers, and offer acceptance")
public class RiderController {

    private final RiderLocationService locationService;
    private final DispatchService dispatchService;

    public RiderController(RiderLocationService locationService, DispatchService dispatchService) {
        this.locationService = locationService;
        this.dispatchService = dispatchService;
    }

    @PostMapping("/{id}/location")
    @PreAuthorize("hasAnyRole('RIDER', 'ADMIN')")
    @Operation(summary = "Update rider live location in Redis GEO and refresh heartbeat")
    public ResponseEntity<LocationUpdateResponse> updateLocation(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateLocationRequest request,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(locationService.updateLocation(
                id, request.latitude(), request.longitude(), request.accuracyMeters(), request.recordedAt(), caller));
    }

    @GetMapping("/{id}/offers")
    @PreAuthorize("hasAnyRole('RIDER', 'ADMIN')")
    @Operation(summary = "Get active dispatch offers for rider")
    public ResponseEntity<RiderOffersResponse> getOffers(
            @PathVariable UUID id,
            @RequestParam(name = "include_historical", defaultValue = "false") boolean includeHistorical,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(locationService.getOffers(id, includeHistorical, caller));
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    @PreAuthorize("hasAnyRole('RIDER', 'ADMIN')")
    @Operation(summary = "Atomically accept a dispatch offer")
    public ResponseEntity<AcceptOfferResponse> acceptOffer(
            @PathVariable UUID id,
            @PathVariable UUID offerId,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        AssignmentEntity assignment = dispatchService.acceptOffer(id, offerId, caller);
        return ResponseEntity.ok(new AcceptOfferResponse(
                assignment.getId(),
                assignment.getOrderId(),
                assignment.getRiderId(),
                assignment.getStatus().name(),
                assignment.getAssignedAt()
        ));
    }
}
