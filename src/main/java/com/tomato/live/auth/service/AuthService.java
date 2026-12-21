package com.tomato.live.auth.service;

import com.tomato.live.auth.dto.AuthDtos.AuthResponse;
import com.tomato.live.auth.dto.AuthDtos.LoginRequest;
import com.tomato.live.auth.dto.AuthDtos.RegisterRequest;
import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.UnauthorizedException;
import com.tomato.live.common.security.JwtService;
import com.tomato.live.customers.dao.CustomerDao;
import com.tomato.live.customers.entity.CustomerEntity;
import com.tomato.live.restaurants.dao.RestaurantDao;
import com.tomato.live.restaurants.entity.RestaurantEntity;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.users.dao.UserDao;
import com.tomato.live.users.entity.Role;
import com.tomato.live.users.entity.UserEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService {

    private final UserDao userDao;
    private final CustomerDao customerDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserDao userDao,
                       CustomerDao customerDao,
                       RestaurantDao restaurantDao,
                       RiderDao riderDao,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userDao = userDao;
        this.customerDao = customerDao;
        this.restaurantDao = restaurantDao;
        this.riderDao = riderDao;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userDao.existsByEmail(email)) {
            throw new ConflictException("EMAIL_EXISTS", "Email is already registered");
        }

        Role requestedRole = request.role() != null ? request.role() : Role.CUSTOMER;
        if (requestedRole == Role.ADMIN) {
            throw new ForbiddenException("ADMIN role cannot be self-assigned during public registration");
        }

        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(requestedRole);
        user = userDao.save(user);

        UUID actorId = createActorProfile(user, request);
        boolean verified = (requestedRole == Role.CUSTOMER);
        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole(), actorId);
        return new AuthResponse(user.getId(), actorId, user.getEmail(), user.getRole(), verified, token);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        UserEntity user = userDao.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password");
        }

        UUID actorId = resolveActorId(user);
        boolean verified = isActorVerified(user);
        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole(), actorId);
        return new AuthResponse(user.getId(), actorId, user.getEmail(), user.getRole(), verified, token);
    }

    private UUID createActorProfile(UserEntity user, RegisterRequest request) {
        return switch (user.getRole()) {
            case CUSTOMER -> {
                CustomerEntity c = new CustomerEntity();
                c.setUserId(user.getId());
                c.setName(request.name());
                c.setDeliveryLatitude(request.latitude() != null ? request.latitude() : 12.9716);
                c.setDeliveryLongitude(request.longitude() != null ? request.longitude() : 77.5946);
                yield customerDao.save(c).getId();
            }
            case RESTAURANT -> {
                RestaurantEntity r = new RestaurantEntity();
                r.setUserId(user.getId());
                r.setName(request.name());
                r.setLatitude(request.latitude() != null ? request.latitude() : 12.9716);
                r.setLongitude(request.longitude() != null ? request.longitude() : 77.5946);
                // Requires admin verification before operating
                r.setActive(false);
                yield restaurantDao.save(r).getId();
            }
            case RIDER -> {
                RiderEntity rider = new RiderEntity();
                rider.setUserId(user.getId());
                rider.setName(request.name());
                rider.setCapacity(request.capacity() != null ? request.capacity() : 2);
                // Requires admin verification before going online or accepting offers
                rider.setActive(false);
                rider.setOnline(false);
                rider.setCurrentLoad(0);
                yield riderDao.save(rider).getId();
            }
            case ADMIN -> user.getId();
        };
    }

    private boolean isActorVerified(UserEntity user) {
        return switch (user.getRole()) {
            case CUSTOMER, ADMIN -> true;
            case RESTAURANT -> restaurantDao.findByUserId(user.getId()).map(RestaurantEntity::isActive).orElse(false);
            case RIDER -> riderDao.findByUserId(user.getId()).map(RiderEntity::isActive).orElse(false);
        };
    }

    private UUID resolveActorId(UserEntity user) {
        return switch (user.getRole()) {
            case CUSTOMER -> customerDao.findByUserId(user.getId()).map(CustomerEntity::getId).orElse(null);
            case RESTAURANT -> restaurantDao.findByUserId(user.getId()).map(RestaurantEntity::getId).orElse(null);
            case RIDER -> riderDao.findByUserId(user.getId()).map(RiderEntity::getId).orElse(null);
            case ADMIN -> user.getId();
        };
    }
}
