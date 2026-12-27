package com.tomato.live.dao.impl;

import com.tomato.live.entity.DispatchOfferEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

interface OfferJpaRepository extends JpaRepository<DispatchOfferEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM DispatchOfferEntity o WHERE o.id = :id")
    Optional<DispatchOfferEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT o FROM DispatchOfferEntity o WHERE o.riderId = :riderId AND o.status = 'ACTIVE' AND o.expiresAt > :now ORDER BY o.offeredAt DESC")
    List<DispatchOfferEntity> findActiveOffersByRiderId(@Param("riderId") UUID riderId, @Param("now") Instant now);

    List<DispatchOfferEntity> findByRiderIdOrderByOfferedAtDesc(UUID riderId);

    @Query("SELECT o FROM DispatchOfferEntity o WHERE o.orderId = :orderId AND o.status = 'ACTIVE' AND o.expiresAt > :now")
    Optional<DispatchOfferEntity> findActiveOfferByOrderId(@Param("orderId") UUID orderId, @Param("now") Instant now);

    @Query(value = "SELECT * FROM dispatch_offers WHERE status = 'ACTIVE' AND expires_at <= :now LIMIT 50 FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<DispatchOfferEntity> findExpiredActiveOffers(@Param("now") Instant now);

    @Query("SELECT DISTINCT o.riderId FROM DispatchOfferEntity o WHERE o.orderId = :orderId")
    Set<UUID> findTriedRiderIdsForOrder(@Param("orderId") UUID orderId);

    List<DispatchOfferEntity> findByOrderIdOrderByOfferedAtDesc(UUID orderId);

    @Modifying
    @Query("UPDATE DispatchOfferEntity o SET o.status = 'CANCELLED' WHERE o.orderId = :orderId AND o.id <> :acceptedOfferId AND o.status = 'ACTIVE'")
    int cancelOtherActiveOffers(@Param("orderId") UUID orderId, @Param("acceptedOfferId") UUID acceptedOfferId);

    @Modifying
    @Query("UPDATE DispatchOfferEntity o SET o.status = 'CANCELLED' WHERE o.orderId = :orderId AND o.status = 'ACTIVE'")
    int cancelAllActiveOffersForOrder(@Param("orderId") UUID orderId);
}
