package com.tomato.live.dao.impl;



import lombok.RequiredArgsConstructor;import com.tomato.live.dao.OfferDao;
import com.tomato.live.entity.DispatchOfferEntity;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class OfferDaoImpl implements OfferDao {

    private final OfferJpaRepository repository;
    @Override
    public DispatchOfferEntity save(DispatchOfferEntity offer) {
        return repository.save(offer);
    }

    @Override
    public Optional<DispatchOfferEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public Optional<DispatchOfferEntity> findByIdForUpdate(UUID id) {
        return repository.findByIdForUpdate(id);
    }

    @Override
    public List<DispatchOfferEntity> findActiveOffersByRiderId(UUID riderId, Instant now) {
        return repository.findActiveOffersByRiderId(riderId, now);
    }

    @Override
    public List<DispatchOfferEntity> findAllOffersByRiderId(UUID riderId) {
        return repository.findByRiderIdOrderByOfferedAtDesc(riderId);
    }

    @Override
    public Optional<DispatchOfferEntity> findActiveOfferByOrderId(UUID orderId, Instant now) {
        return repository.findActiveOfferByOrderId(orderId, now);
    }

    @Override
    public List<DispatchOfferEntity> findExpiredActiveOffers(Instant now) {
        return repository.findExpiredActiveOffers(now);
    }

    @Override
    public Set<UUID> findTriedRiderIdsForOrder(UUID orderId) {
        return repository.findTriedRiderIdsForOrder(orderId);
    }

    @Override
    public List<DispatchOfferEntity> findByOrderId(UUID orderId) {
        return repository.findByOrderIdOrderByOfferedAtDesc(orderId);
    }

    @Override
    public int cancelOtherActiveOffers(UUID orderId, UUID acceptedOfferId) {
        return repository.cancelOtherActiveOffers(orderId, acceptedOfferId);
    }

    @Override
    public int cancelAllActiveOffersForOrder(UUID orderId) {
        return repository.cancelAllActiveOffersForOrder(orderId);
    }
}
