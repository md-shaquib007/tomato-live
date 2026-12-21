package com.tomato.live.admin.service;

import com.tomato.live.admin.dto.AdminDtos.AssignRoleRequest;
import com.tomato.live.admin.dto.AdminDtos.AssignRoleResponse;
import com.tomato.live.admin.dto.AdminDtos.PendingActorSummary;
import com.tomato.live.admin.dto.AdminDtos.PendingVerificationsResponse;
import com.tomato.live.admin.dto.AdminDtos.VerificationResponse;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.customers.dao.CustomerDao;
import com.tomato.live.customers.entity.CustomerEntity;
import com.tomato.live.restaurants.dao.RestaurantDao;
import com.tomato.live.restaurants.entity.RestaurantEntity;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.dao.RiderLocationDao;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.users.dao.UserDao;
import com.tomato.live.users.entity.Role;
import com.tomato.live.users.entity.UserEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final UserDao userDao;
    private final CustomerDao customerDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final RiderLocationDao riderLocationDao;

    public AdminService(UserDao userDao,
                        CustomerDao customerDao,
                        RestaurantDao restaurantDao,
                        RiderDao riderDao,
                        RiderLocationDao riderLocationDao) {
        this.userDao = userDao;
        this.customerDao = customerDao;
        this.restaurantDao = restaurantDao;
        this.riderDao = riderDao;
        this.riderLocationDao = riderLocationDao;
    }

    @Transactional(readOnly = true)
    public PendingVerificationsResponse listPending() {
        List<PendingActorSummary> restaurants = restaurantDao.findPendingVerification().stream()
                .map(r -> new PendingActorSummary(r.getId(), r.getUserId(), r.getName()))
                .toList();
        List<PendingActorSummary> riders = riderDao.findPendingVerification().stream()
                .map(r -> new PendingActorSummary(r.getId(), r.getUserId(), r.getName()))
                .toList();
        return new PendingVerificationsResponse(restaurants, riders);
    }

    @Transactional
    public VerificationResponse verifyRestaurant(UUID restaurantId, boolean approved) {
        RestaurantEntity restaurant = restaurantDao.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("RESTAURANT_NOT_FOUND", "Restaurant not found"));
        restaurant.setActive(approved);
        restaurant = restaurantDao.save(restaurant);
        log.info("Admin updated restaurant verification: restaurantId={}, active={}", restaurantId, approved);
        return new VerificationResponse(restaurant.getId(), "RESTAURANT", restaurant.isActive());
    }

    @Transactional
    public VerificationResponse verifyRider(UUID riderId, boolean approved) {
        RiderEntity rider = riderDao.findById(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("RIDER_NOT_FOUND", "Rider not found"));
        rider.setActive(approved);
        if (!approved) {
            rider.setOnline(false);
            riderLocationDao.removeGeoLocation(riderId);
        }
        rider = riderDao.save(rider);
        log.info("Admin updated rider verification: riderId={}, active={}", riderId, approved);
        return new VerificationResponse(rider.getId(), "RIDER", rider.isActive());
    }

    @Transactional
    public AssignRoleResponse assignRole(UUID userId, AssignRoleRequest request) {
        UserEntity user = userDao.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        user.setRole(request.role());
        userDao.save(user);

        UUID actorId = ensureVerifiedActorProfile(user, request);
        log.info("Admin assigned role: userId={}, role={}, actorId={}", userId, request.role(), actorId);
        return new AssignRoleResponse(userId, actorId, request.role());
    }

    private UUID ensureVerifiedActorProfile(UserEntity user, AssignRoleRequest request) {
        String displayName = (request.name() != null && !request.name().isBlank())
                ? request.name()
                : user.getEmail();

        return switch (user.getRole()) {
            case CUSTOMER -> customerDao.findByUserId(user.getId())
                    .map(CustomerEntity::getId)
                    .orElseGet(() -> {
                        CustomerEntity c = new CustomerEntity();
                        c.setUserId(user.getId());
                        c.setName(displayName);
                        c.setDeliveryLatitude(request.latitude() != null ? request.latitude() : 12.9716);
                        c.setDeliveryLongitude(request.longitude() != null ? request.longitude() : 77.5946);
                        return customerDao.save(c).getId();
                    });
            case RESTAURANT -> restaurantDao.findByUserId(user.getId())
                    .map(r -> {
                        r.setActive(true);
                        return restaurantDao.save(r).getId();
                    })
                    .orElseGet(() -> {
                        RestaurantEntity r = new RestaurantEntity();
                        r.setUserId(user.getId());
                        r.setName(displayName);
                        r.setLatitude(request.latitude() != null ? request.latitude() : 12.9716);
                        r.setLongitude(request.longitude() != null ? request.longitude() : 77.5946);
                        r.setActive(true);
                        return restaurantDao.save(r).getId();
                    });
            case RIDER -> riderDao.findByUserId(user.getId())
                    .map(r -> {
                        r.setActive(true);
                        return riderDao.save(r).getId();
                    })
                    .orElseGet(() -> {
                        RiderEntity r = new RiderEntity();
                        r.setUserId(user.getId());
                        r.setName(displayName);
                        r.setCapacity(request.capacity() != null && request.capacity() > 0 ? request.capacity() : 2);
                        r.setActive(true);
                        r.setOnline(false);
                        r.setCurrentLoad(0);
                        return riderDao.save(r).getId();
                    });
            case ADMIN -> user.getId();
        };
    }
}
