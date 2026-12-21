package com.tomato.live.dao.impl;


import com.tomato.live.dao.CustomerDao;
import com.tomato.live.entity.CustomerEntity;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class CustomerDaoImpl implements CustomerDao {

    private final CustomerJpaRepository repository;

    public CustomerDaoImpl(CustomerJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public CustomerEntity save(CustomerEntity customer) {
        return repository.save(customer);
    }

    @Override
    public Optional<CustomerEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public Optional<CustomerEntity> findByUserId(UUID userId) {
        return repository.findByUserId(userId);
    }
}
