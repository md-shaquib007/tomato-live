package com.tomato.live.dao.impl;


import com.tomato.live.dao.RestaurantDao;
import com.tomato.live.entity.RestaurantEntity;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class RestaurantDaoImpl implements RestaurantDao {

    private final RestaurantJpaRepository repository;

    public RestaurantDaoImpl(RestaurantJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public RestaurantEntity save(RestaurantEntity restaurant) {
        return repository.save(restaurant);
    }

    @Override
    public Optional<RestaurantEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public Optional<RestaurantEntity> findByUserId(UUID userId) {
        return repository.findByUserId(userId);
    }

    @Override
    public java.util.List<RestaurantEntity> findPendingVerification() {
        return repository.findByActiveFalse();
    }
}
