package com.tomato.live.service;

import com.tomato.live.dto.AdminDtos.AssignRoleRequest;
import com.tomato.live.dto.AdminDtos.AssignRoleResponse;
import com.tomato.live.dto.AdminDtos.PendingVerificationsResponse;
import com.tomato.live.dto.AdminDtos.VerificationResponse;

import java.util.UUID;

public interface AdminService {
    PendingVerificationsResponse listPending();
    VerificationResponse verifyRestaurant(UUID restaurantId, boolean approved);
    VerificationResponse verifyRider(UUID riderId, boolean approved);
    AssignRoleResponse assignRole(UUID userId, AssignRoleRequest request);
}
