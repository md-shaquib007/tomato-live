package com.tomato.live.security;

import com.tomato.live.entity.Role;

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
