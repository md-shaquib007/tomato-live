package com.tomato.live.eval.service;

import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.security.JwtService;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.customers.dao.CustomerDao;
import com.tomato.live.customers.entity.CustomerEntity;
import com.tomato.live.eval.dto.EvalDtos.CreateEvalActorsRequest;
import com.tomato.live.eval.dto.EvalDtos.CreateEvalActorsResponse;
import com.tomato.live.eval.dto.EvalDtos.EvalCustomer;
import com.tomato.live.eval.dto.EvalDtos.EvalRestaurant;
import com.tomato.live.eval.dto.EvalDtos.EvalRider;
import com.tomato.live.restaurants.dao.RestaurantDao;
import com.tomato.live.restaurants.entity.RestaurantEntity;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.dao.RiderLocationDao;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.users.dao.UserDao;
import com.tomato.live.users.entity.Role;
import com.tomato.live.users.entity.UserEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class EvalActorService {

    private final TomatoProperties properties;
    private final UserDao userDao;
    private final CustomerDao customerDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final RiderLocationDao riderLocationDao;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public EvalActorService(TomatoProperties properties,
                            UserDao userDao,
                            CustomerDao customerDao,
                            RestaurantDao restaurantDao,
                            RiderDao riderDao,
                            RiderLocationDao riderLocationDao,
                            PasswordEncoder passwordEncoder,
                            JwtService jwtService) {
        this.properties = properties;
        this.userDao = userDao;
        this.customerDao = customerDao;
        this.restaurantDao = restaurantDao;
        this.riderDao = riderDao;
        this.riderLocationDao = riderLocationDao;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public CreateEvalActorsResponse createActors(CreateEvalActorsRequest request) {
        if (!properties.getEval().isEnabled()) {
            throw new ForbiddenException("Evaluation endpoint is disabled unless EVAL_MODE=true");
        }

        String batch = UUID.randomUUID().toString().substring(0, 8);
        String defaultHash = passwordEncoder.encode("eval-password-" + batch);
        double baseLat = request.near().lat();
        double baseLng = request.near().lng();
        int capacity = request.riderCapacity() != null ? request.riderCapacity() : 2;
        Instant now = Instant.now();
        Duration ttl = Duration.ofSeconds(properties.getDispatch().getRiderOfflineSeconds());

        List<EvalRider> riders = new ArrayList<>();
        for (int i = 0; i < request.riders(); i++) {
            UserEntity user = saveUser("eval-rider-" + batch + "-" + i + "@tomato.local", defaultHash, Role.RIDER);
            double lat = baseLat + (i * 0.0005);
            double lng = baseLng + (i * 0.0005);
            RiderEntity rider = new RiderEntity();
            rider.setUserId(user.getId());
            rider.setName("Eval Rider " + i);
            rider.setCapacity(capacity);
            rider.setActive(true);
            rider.setOnline(true);
            rider.setLastSeenAt(now);
            rider.setCurrentLoad(0);
            rider.setCurrentLatitude(lat);
            rider.setCurrentLongitude(lng);
            rider = riderDao.save(rider);

            riderLocationDao.saveGeoLocation(rider.getId(), lat, lng, 5.0, now, ttl);
            String token = jwtService.generateToken(user.getId(), user.getEmail(), Role.RIDER, rider.getId());
            riders.add(new EvalRider(rider.getId(), token, capacity));
        }

        List<EvalRestaurant> restaurants = new ArrayList<>();
        for (int i = 0; i < request.restaurants(); i++) {
            UserEntity user = saveUser("eval-rest-" + batch + "-" + i + "@tomato.local", defaultHash, Role.RESTAURANT);
            RestaurantEntity rest = new RestaurantEntity();
            rest.setUserId(user.getId());
            rest.setName("Eval Restaurant " + i);
            rest.setLatitude(baseLat + (i * 0.0003));
            rest.setLongitude(baseLng + (i * 0.0003));
            rest.setActive(true);
            rest = restaurantDao.save(rest);

            String token = jwtService.generateToken(user.getId(), user.getEmail(), Role.RESTAURANT, rest.getId());
            restaurants.add(new EvalRestaurant(rest.getId(), token));
        }

        List<EvalCustomer> customers = new ArrayList<>();
        for (int i = 0; i < request.customers(); i++) {
            UserEntity user = saveUser("eval-cust-" + batch + "-" + i + "@tomato.local", defaultHash, Role.CUSTOMER);
            CustomerEntity cust = new CustomerEntity();
            cust.setUserId(user.getId());
            cust.setName("Eval Customer " + i);
            cust.setDeliveryLatitude(baseLat + 0.01 + (i * 0.0003));
            cust.setDeliveryLongitude(baseLng + 0.01 + (i * 0.0003));
            cust = customerDao.save(cust);

            String token = jwtService.generateToken(user.getId(), user.getEmail(), Role.CUSTOMER, cust.getId());
            customers.add(new EvalCustomer(cust.getId(), token));
        }

        return new CreateEvalActorsResponse(riders, restaurants, customers);
    }

    private UserEntity saveUser(String email, String passwordHash, Role role) {
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPasswordHash(passwordHash);
        user.setRole(role);
        return userDao.save(user);
    }
}
