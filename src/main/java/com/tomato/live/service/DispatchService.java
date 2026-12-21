package com.tomato.live.service;

import com.tomato.live.entity.AssignmentEntity;
import com.tomato.live.entity.DispatchOfferEntity;
import com.tomato.live.security.AuthenticatedUser;

import java.util.Optional;
import java.util.UUID;

public interface DispatchService {
    Optional<DispatchOfferEntity> dispatchOrder(UUID orderId);
    AssignmentEntity acceptOffer(UUID riderId, UUID offerId, AuthenticatedUser caller);
}
