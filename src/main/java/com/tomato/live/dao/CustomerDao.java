package com.tomato.live.dao;

import com.tomato.live.entity.CustomerEntity;

import java.util.Optional;
import java.util.UUID;

public interface CustomerDao {
    CustomerEntity save(CustomerEntity customer);
    Optional<CustomerEntity> findById(UUID id);
    Optional<CustomerEntity> findByUserId(UUID userId);
}
