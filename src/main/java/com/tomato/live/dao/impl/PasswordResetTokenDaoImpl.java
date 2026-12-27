package com.tomato.live.dao.impl;

import com.tomato.live.dao.PasswordResetTokenDao;
import com.tomato.live.entity.PasswordResetTokenEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class PasswordResetTokenDaoImpl implements PasswordResetTokenDao {

    private final PasswordResetTokenJpaRepository repository;

    @Override
    public PasswordResetTokenEntity save(PasswordResetTokenEntity token) {
        return repository.save(token);
    }

    @Override
    public Optional<PasswordResetTokenEntity> findByTokenHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash);
    }

    @Override
    public int invalidateActiveTokensForUser(UUID userId, Instant now) {
        return repository.invalidateActiveTokensForUser(userId, now);
    }
}
