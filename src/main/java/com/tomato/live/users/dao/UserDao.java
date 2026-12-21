package com.tomato.live.users.dao;

import com.tomato.live.users.entity.UserEntity;

import java.util.Optional;
import java.util.UUID;

public interface UserDao {
    UserEntity save(UserEntity user);
    Optional<UserEntity> findById(UUID id);
    Optional<UserEntity> findByEmail(String email);
    boolean existsByEmail(String email);
}
