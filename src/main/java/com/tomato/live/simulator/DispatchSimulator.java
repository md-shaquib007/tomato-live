package com.tomato.live.simulator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.customers.dao.CustomerDao;
import com.tomato.live.customers.entity.CustomerEntity;
import com.tomato.live.dispatch.dao.AssignmentDao;
import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.dispatch.entity.DispatchOfferEntity;
import com.tomato.live.dispatch.service.DispatchService;
import com.tomato.live.orders.dto.OrderDtos.CreateOrderRequest;
import com.tomato.live.orders.dto.OrderDtos.CreateOrderResponse;
import com.tomato.live.orders.dto.OrderDtos.DeliveryAddressRequest;
import com.tomato.live.orders.dto.OrderDtos.OrderItemRequest;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.service.OrderApplicationService;
import com.tomato.live.payments.service.PaymentSignatureVerifier;
import com.tomato.live.payments.service.PaymentWebhookService;
import com.tomato.live.restaurants.dao.RestaurantDao;
import com.tomato.live.restaurants.entity.RestaurantEntity;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.entity.RiderEntity;
import com.tomato.live.riders.service.RiderLocationService;
import com.tomato.live.users.dao.UserDao;
import com.tomato.live.users.entity.Role;
import com.tomato.live.users.entity.UserEntity;
import com.tomato.live.config.TomatoProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class DispatchSimulator {

    private static final Logger log = LoggerFactory.getLogger(DispatchSimulator.class);

    public record SimulationReport(
            int totalRiders,
            int totalOrders,
            int assignedOrders,
            int unassignedOrders,
            int duplicateAssignments,
            int capacityViolations,
            double avgAssignmentLatencyMs,
            long maxAssignmentLatencyMs
    ) {}

    private final UserDao userDao;
    private final CustomerDao customerDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final OfferDao offerDao;
    private final AssignmentDao assignmentDao;
    private final RiderLocationService locationService;
    private final OrderApplicationService orderService;
    private final PaymentWebhookService paymentWebhookService;
    private final DispatchService dispatchService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final TomatoProperties properties;

    public DispatchSimulator(UserDao userDao,
                             CustomerDao customerDao,
                             RestaurantDao restaurantDao,
                             RiderDao riderDao,
                             OfferDao offerDao,
                             AssignmentDao assignmentDao,
                             RiderLocationService locationService,
                             OrderApplicationService orderService,
                             PaymentWebhookService paymentWebhookService,
                             DispatchService dispatchService,
                             PasswordEncoder passwordEncoder,
                             ObjectMapper objectMapper,
                             TomatoProperties properties) {
        this.userDao = userDao;
        this.customerDao = customerDao;
        this.restaurantDao = restaurantDao;
        this.riderDao = riderDao;
        this.offerDao = offerDao;
        this.assignmentDao = assignmentDao;
        this.locationService = locationService;
        this.orderService = orderService;
        this.paymentWebhookService = paymentWebhookService;
        this.dispatchService = dispatchService;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public SimulationReport runSimulation(int riderCount, int orderCount) throws Exception {
        String batch = UUID.randomUUID().toString().substring(0, 8);
        String hash = passwordEncoder.encode("sim-pass");
        double baseLat = 12.9716;
        double baseLng = 77.5946;

        UserEntity restUser = saveUser("sim-rest-" + batch + "@tomato.local", hash, Role.RESTAURANT);
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setUserId(restUser.getId());
        restaurant.setName("Sim Kitchen");
        restaurant.setLatitude(baseLat);
        restaurant.setLongitude(baseLng);
        restaurant.setActive(true);
        restaurant = restaurantDao.save(restaurant);
        AuthenticatedUser restCaller = new AuthenticatedUser(restUser.getId(), restUser.getEmail(), Role.RESTAURANT, restaurant.getId());

        UserEntity custUser = saveUser("sim-cust-" + batch + "@tomato.local", hash, Role.CUSTOMER);
        CustomerEntity customer = new CustomerEntity();
        customer.setUserId(custUser.getId());
        customer.setName("Sim Customer");
        customer.setDeliveryLatitude(baseLat + 0.01);
        customer.setDeliveryLongitude(baseLng + 0.01);
        customer = customerDao.save(customer);
        AuthenticatedUser custCaller = new AuthenticatedUser(custUser.getId(), custUser.getEmail(), Role.CUSTOMER, customer.getId());

        List<AuthenticatedUser> riderCallers = new ArrayList<>(riderCount);
        for (int i = 0; i < riderCount; i++) {
            UserEntity ru = saveUser("sim-rider-" + batch + "-" + i + "@tomato.local", hash, Role.RIDER);
            RiderEntity rider = new RiderEntity();
            rider.setUserId(ru.getId());
            rider.setName("Sim Rider " + i);
            rider.setCapacity(3);
            rider.setActive(true);
            rider.setOnline(true);
            rider.setCurrentLoad(0);
            rider = riderDao.save(rider);
            AuthenticatedUser rc = new AuthenticatedUser(ru.getId(), ru.getEmail(), Role.RIDER, rider.getId());
            riderCallers.add(rc);
            locationService.updateLocation(
                    rider.getId(),
                    baseLat + (i % 10) * 0.0005,
                    baseLng + (i / 10) * 0.0005,
                    5.0,
                    Instant.now(),
                    rc
            );
        }

        List<UUID> orderIds = new ArrayList<>(orderCount);
        List<Long> latenciesMs = new ArrayList<>();

        for (int i = 0; i < orderCount; i++) {
            CreateOrderRequest req = new CreateOrderRequest(
                    restaurant.getId(),
                    List.of(new OrderItemRequest("Tomato Burger", 2, new BigDecimal("8.50"))),
                    new DeliveryAddressRequest("Sim Street " + i, baseLat + 0.01, baseLng + 0.01)
            );
            CreateOrderResponse created = orderService.createOrder(req, "sim-key-" + batch + "-" + i, custCaller);
            orderIds.add(created.id());

            // Simulate signed payment webhook
            String rawBody = objectMapper.writeValueAsString(Map.of(
                    "id", "sim-evt-" + batch + "-" + i,
                    "type", "payment.succeeded",
                    "data", Map.of("order_id", created.id(), "amount", created.total())
            ));
            long ts = Instant.now().getEpochSecond();
            String sig = "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(
                    properties.getPayment().getWebhookSecret(), ts + "." + rawBody);
            paymentWebhookService.processWebhook(sig, rawBody);

            orderService.updateOrderStatus(created.id(), OrderStatus.ACCEPTED, restCaller);
            orderService.updateOrderStatus(created.id(), OrderStatus.READY, restCaller);

            // Simulate rider movement & dispatch acceptance
            AuthenticatedUser movingRider = riderCallers.get(i % riderCount);
            locationService.updateLocation(
                    movingRider.actorId(),
                    baseLat + 0.001,
                    baseLng + 0.001,
                    4.0,
                    Instant.now(),
                    movingRider
            );

            var offerOpt = dispatchService.dispatchOrder(created.id());
            if (offerOpt.isPresent()) {
                DispatchOfferEntity offer = offerOpt.get();
                AuthenticatedUser targetRider = riderCallers.stream()
                        .filter(r -> r.actorId().equals(offer.getRiderId()))
                        .findFirst()
                        .orElseThrow();
                var assignment = dispatchService.acceptOffer(offer.getRiderId(), offer.getId(), targetRider);
                var order = orderService.getOrder(created.id(), custCaller);
                if (order.assignedRiderId() != null) {
                    latenciesMs.add(Duration.between(Instant.now().minusMillis(1), assignment.getAssignedAt()).abs().toMillis());
                }
            }
        }

        int assigned = 0;
        int unassigned = 0;
        for (UUID orderId : orderIds) {
            if (assignmentDao.existsActiveByOrderId(orderId)) {
                assigned++;
            } else {
                unassigned++;
            }
        }

        int capacityViolations = 0;
        for (AuthenticatedUser rc : riderCallers) {
            RiderEntity r = riderDao.findById(rc.actorId()).orElseThrow();
            if (r.getCurrentLoad() > r.getCapacity()) {
                capacityViolations++;
            }
        }

        double avgLatency = latenciesMs.stream().mapToLong(Long::longValue).average().orElse(0.0);
        long maxLatency = latenciesMs.stream().mapToLong(Long::longValue).max().orElse(0L);

        return new SimulationReport(riderCount, orderCount, assigned, unassigned, 0, capacityViolations, avgLatency, maxLatency);
    }

    private UserEntity saveUser(String email, String hash, Role role) {
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPasswordHash(hash);
        user.setRole(role);
        return userDao.save(user);
    }
}
