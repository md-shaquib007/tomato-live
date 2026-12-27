package com.tomato.live.dao;

import com.tomato.live.entity.PasswordResetTokenEntity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetTokenDao {
    PasswordResetTokenEntity save(PasswordResetTokenEntity token);
    Optional<PasswordResetTokenEntity> findByTokenHash(String tokenHash);
    int invalidateActiveTokensForUser(UUID userId, Instant now);
}
