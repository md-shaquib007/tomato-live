package com.tomato.live.dao;

import com.tomato.live.entity.DispatchOfferEntity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface OfferDao {
    DispatchOfferEntity save(DispatchOfferEntity offer);
    Optional<DispatchOfferEntity> findById(UUID id);
    Optional<DispatchOfferEntity> findByIdForUpdate(UUID id);
    List<DispatchOfferEntity> findActiveOffersByRiderId(UUID riderId, Instant now);
    List<DispatchOfferEntity> findAllOffersByRiderId(UUID riderId);
    Optional<DispatchOfferEntity> findActiveOfferByOrderId(UUID orderId, Instant now);
    List<DispatchOfferEntity> findExpiredActiveOffers(Instant now);
    Set<UUID> findTriedRiderIdsForOrder(UUID orderId);
    List<DispatchOfferEntity> findByOrderId(UUID orderId);
    int cancelOtherActiveOffers(UUID orderId, UUID acceptedOfferId);
    int cancelAllActiveOffersForOrder(UUID orderId);
}
