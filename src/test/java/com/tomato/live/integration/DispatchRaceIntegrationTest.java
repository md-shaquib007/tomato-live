package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dispatch.dao.AssignmentDao;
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

class DispatchRaceIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TomatoProperties properties;
    @Autowired private OfferDao offerDao;
    @Autowired private AssignmentDao assignmentDao;
    @Autowired private RiderDao riderDao;

    @Test
    void twentyParallelAcceptRequestsProduceExactlyOneWinner() throws Exception {
        int riderCount = 20;
        String actorsJson = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "riders": %d,
                                  "restaurants": 1,
                                  "customers": 1,
                                  "near": {"lat": 12.9716, "lng": 77.5946},
                                  "rider_capacity": 1
                                }
                                """.formatted(riderCount)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        String restaurantId = actors.get("restaurants").get(0).get("id").asText();
        String restaurantToken = actors.get("restaurants").get(0).get("token").asText();
        String customerToken = actors.get("customers").get(0).get("token").asText();

        String orderJson = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "race-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurant_id": "%s",
                                  "items": [{"name": "Race Burger", "quantity": 1, "unit_price": 10.00}],
                                  "delivery_address": {"line1": "Race St", "latitude": 12.98, "longitude": 77.60}
                                }
                                """.formatted(restaurantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID orderId = UUID.fromString(objectMapper.readTree(orderJson).get("id").asText());

        String webhookBody = """
                {"id":"evt_%s","type":"payment.succeeded","data":{"order_id":"%s","amount":18.00}}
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

        // Create active offers for all 20 riders to simulate a multi-rider race
        List<DispatchOfferEntity> offers = new ArrayList<>();
        List<String> riderTokens = new ArrayList<>();
        Instant now = Instant.now();
        for (int i = 0; i < riderCount; i++) {
            UUID rId = UUID.fromString(actors.get("riders").get(i).get("id").asText());
            riderTokens.add(actors.get("riders").get(i).get("token").asText());
            DispatchOfferEntity offer = new DispatchOfferEntity();
            offer.setOrderId(orderId);
            offer.setRiderId(rId);
            offer.setStatus(OfferStatus.ACTIVE);
            offer.setDistanceMeters(100 + i);
            offer.setOfferedAt(now);
            offer.setExpiresAt(now.plusSeconds(60));
            offers.add(offerDao.save(offer));
        }

        ExecutorService pool = Executors.newFixedThreadPool(riderCount);
        CountDownLatch ready = new CountDownLatch(riderCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < riderCount; i++) {
            DispatchOfferEntity offer = offers.get(i);
            String token = riderTokens.get(i);
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/riders/" + offer.getRiderId() + "/offers/" + offer.getId() + "/accept")
                                .header("Authorization", "Bearer " + token))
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
            int status = f.get();
            if (status == 200) {
                successes++;
            } else if (status == 409) {
                conflicts++;
            } else {
                throw new AssertionError("Unexpected HTTP status during race: " + status);
            }
        }
        pool.shutdown();

        assertThat(successes).isEqualTo(1);
        assertThat(conflicts).isEqualTo(riderCount - 1);
        assertThat(assignmentDao.existsActiveByOrderId(orderId)).isTrue();

        for (int i = 0; i < riderCount; i++) {
            UUID rId = UUID.fromString(actors.get("riders").get(i).get("id").asText());
            RiderEntity rider = riderDao.findById(rId).orElseThrow();
            assertThat(rider.getCurrentLoad()).isLessThanOrEqualTo(rider.getCapacity());
        }
    }
}
