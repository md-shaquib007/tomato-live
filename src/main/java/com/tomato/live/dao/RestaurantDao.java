package com.tomato.live.dao;

import com.tomato.live.entity.RestaurantEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RestaurantDao {
    RestaurantEntity save(RestaurantEntity restaurant);
    Optional<RestaurantEntity> findById(UUID id);
    Optional<RestaurantEntity> findByUserId(UUID userId);
    List<RestaurantEntity> findPendingVerification();
}
