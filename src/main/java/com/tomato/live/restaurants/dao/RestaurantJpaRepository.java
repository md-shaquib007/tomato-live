package com.tomato.live.restaurants.dao;

import com.tomato.live.restaurants.entity.RestaurantEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface RestaurantJpaRepository extends JpaRepository<RestaurantEntity, UUID> {
    Optional<RestaurantEntity> findByUserId(UUID userId);
    List<RestaurantEntity> findByActiveFalse();
}
