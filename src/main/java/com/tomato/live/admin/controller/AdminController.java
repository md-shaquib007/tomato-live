package com.tomato.live.admin.controller;

import com.tomato.live.admin.dto.AdminDtos.AssignRoleRequest;
import com.tomato.live.admin.dto.AdminDtos.AssignRoleResponse;
import com.tomato.live.admin.dto.AdminDtos.PendingVerificationsResponse;
import com.tomato.live.admin.dto.AdminDtos.VerificationResponse;
import com.tomato.live.admin.dto.AdminDtos.VerifyActorRequest;
import com.tomato.live.admin.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Admin role assignment and rider/restaurant verification")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/pending")
    @Operation(summary = "List restaurants and riders pending admin verification")
    public ResponseEntity<PendingVerificationsResponse> listPending() {
        return ResponseEntity.ok(adminService.listPending());
    }

    @PostMapping("/restaurants/{id}/verify")
    @Operation(summary = "Approve or suspend a restaurant account")
    public ResponseEntity<VerificationResponse> verifyRestaurant(
            @PathVariable UUID id,
            @Valid @RequestBody VerifyActorRequest request) {
        return ResponseEntity.ok(adminService.verifyRestaurant(id, request.approved()));
    }

    @PostMapping("/riders/{id}/verify")
    @Operation(summary = "Approve or suspend a rider account")
    public ResponseEntity<VerificationResponse> verifyRider(
            @PathVariable UUID id,
            @Valid @RequestBody VerifyActorRequest request) {
        return ResponseEntity.ok(adminService.verifyRider(id, request.approved()));
    }

    @PostMapping("/users/{userId}/role")
    @Operation(summary = "Assign a role to a user and provision/activate their profile")
    public ResponseEntity<AssignRoleResponse> assignRole(
            @PathVariable UUID userId,
            @Valid @RequestBody AssignRoleRequest request) {
        return ResponseEntity.ok(adminService.assignRole(userId, request));
    }
}
