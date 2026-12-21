package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.dispatch.entity.DispatchOfferEntity;
import com.tomato.live.dispatch.entity.OfferStatus;
import com.tomato.live.payments.service.PaymentSignatureVerifier;
import com.tomato.live.riders.dao.RiderDao;
import com.tomato.live.riders.entity.RiderEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CapacityRaceIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TomatoProperties properties;
    @Autowired private OfferDao offerDao;
    @Autowired private RiderDao riderDao;

    @Test
    void riderWithCapacityTwoAcceptsAtMostTwoOfThreeConcurrentOffers() throws Exception {
        String actorsJson = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "riders": 1,
                                  "restaurants": 1,
                                  "customers": 1,
                                  "near": {"lat": 12.9716, "lng": 77.5946},
                                  "rider_capacity": 2
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        UUID riderId = UUID.fromString(actors.get("riders").get(0).get("id").asText());
        String riderToken = actors.get("riders").get(0).get("token").asText();
        String restaurantId = actors.get("restaurants").get(0).get("id").asText();
        String restaurantToken = actors.get("restaurants").get(0).get("token").asText();
        String customerToken = actors.get("customers").get(0).get("token").asText();

        List<DispatchOfferEntity> offers = new ArrayList<>();
        Instant now = Instant.now();

        for (int i = 0; i < 3; i++) {
            String orderJson = mockMvc.perform(post("/api/orders")
                            .header("Authorization", "Bearer " + customerToken)
                            .header("Idempotency-Key", "cap-" + i + "-" + UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "restaurant_id": "%s",
                                      "items": [{"name": "Item", "quantity": 1, "unit_price": 10.00}],
                                      "delivery_address": {"line1": "Main St", "latitude": 12.98, "longitude": 77.60}
                                    }
                                    """.formatted(restaurantId)))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();

            UUID orderId = UUID.fromString(objectMapper.readTree(orderJson).get("id").asText());

            String webhookBody = """
                    {"id":"evt_cap_%s","type":"payment.succeeded","data":{"order_id":"%s","amount":18.00}}
                    """.formatted(UUID.randomUUID(), orderId).trim();
            long ts = Instant.now().getEpochSecond();
            String sig = "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(
                    properties.getPayment().getWebhookSecret(), ts + "." + webhookBody);

            mockMvc.perform(post("/api/payments/webhook")
                            .header("X-Signature", sig)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(webhookBody))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/api/orders/" + orderId + "/status")
                            .header("Authorization", "Bearer " + restaurantToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"status": "ACCEPTED"}
                                    """))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/api/orders/" + orderId + "/status")
                            .header("Authorization", "Bearer " + restaurantToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"status": "READY"}
                                    """))
                    .andExpect(status().isOk());

            DispatchOfferEntity offer = new DispatchOfferEntity();
            offer.setOrderId(orderId);
            offer.setRiderId(riderId);
            offer.setStatus(OfferStatus.ACTIVE);
            offer.setDistanceMeters(100);
            offer.setOfferedAt(now);
            offer.setExpiresAt(now.plusSeconds(60));
            offers.add(offerDao.save(offer));
        }

        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (DispatchOfferEntity offer : offers) {
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/riders/" + riderId + "/offers/" + offer.getId() + "/accept")
                                .header("Authorization", "Bearer " + riderToken))
                        .andReturn();
                return res.getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        ready.await();
        start.countDown();

        int successes = 0;
        int conflicts = 0;
        for (Future<Integer> f : futures) {
            int st = f.get();
            if (st == 200) successes++;
            else if (st == 409) conflicts++;
        }
        pool.shutdown();

        assertThat(successes).isEqualTo(2);
        assertThat(conflicts).isEqualTo(1);

        RiderEntity rider = riderDao.findById(riderId).orElseThrow();
        assertThat(rider.getCurrentLoad()).isEqualTo(2);
        assertThat(rider.getCurrentLoad()).isLessThanOrEqualTo(rider.getCapacity());
    }
}
