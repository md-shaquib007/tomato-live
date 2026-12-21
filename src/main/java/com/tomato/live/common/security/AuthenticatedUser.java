package com.tomato.live.common.security;

import com.tomato.live.users.entity.Role;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email,
        Role role,
        UUID actorId
) {
    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
