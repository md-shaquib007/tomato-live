package com.tomato.live.dao;

import com.tomato.live.entity.UserEntity;

import java.util.Optional;
import java.util.UUID;

public interface UserDao {
    UserEntity save(UserEntity user);
    Optional<UserEntity> findById(UUID id);
    Optional<UserEntity> findByEmail(String email);
    boolean existsByEmail(String email);
}
