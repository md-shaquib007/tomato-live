package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dispatch.dao.OfferDao;
import com.tomato.live.dispatch.entity.DispatchOfferEntity;
import com.tomato.live.dispatch.entity.OfferStatus;
import com.tomato.live.dispatch.worker.OfferExpiryScheduler;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.payments.service.PaymentSignatureVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DispatchIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TomatoProperties properties;
    @Autowired private OfferDao offerDao;
    @Autowired private OfferExpiryScheduler offerExpiryScheduler;

    @Test
    void readyOrderDispatchesToNearestRiderAndMovesToNextOnExpiry() throws Exception {
        String actorsJson = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "riders": 2,
                                  "restaurants": 1,
                                  "customers": 1,
                                  "near": {"lat": 12.9716, "lng": 77.5946},
                                  "rider_capacity": 2
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        String rider1Id = actors.get("riders").get(0).get("id").asText();
        String rider1Token = actors.get("riders").get(0).get("token").asText();
        String rider2Id = actors.get("riders").get(1).get("id").asText();
        String rider2Token = actors.get("riders").get(1).get("token").asText();
        String restaurantId = actors.get("restaurants").get(0).get("id").asText();
        String restaurantToken = actors.get("restaurants").get(0).get("token").asText();
        String customerToken = actors.get("customers").get(0).get("token").asText();

        // Position rider1 closer than rider2
        mockMvc.perform(post("/api/riders/" + rider1Id + "/location")
                        .header("Authorization", "Bearer " + rider1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 12.9717, "longitude": 77.5947, "accuracy_meters": 5, "recorded_at": "%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/riders/" + rider2Id + "/location")
                        .header("Authorization", "Bearer " + rider2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 12.9750, "longitude": 77.5980, "accuracy_meters": 5, "recorded_at": "%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isOk());

        String orderJson = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "disp-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurant_id": "%s",
                                  "items": [{"name": "Burger", "quantity": 1, "unit_price": 10.00}],
                                  "delivery_address": {"line1": "Main St", "latitude": 12.98, "longitude": 77.60}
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
                                {"status": "%s"}
                                """.formatted(OrderStatus.ACCEPTED)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "%s"}
                                """.formatted(OrderStatus.READY)))
                .andExpect(status().isOk());

        // Wait for async RabbitMQ worker to create offer for nearest rider (rider1)
        DispatchOfferEntity firstOffer = waitForActiveOffer(orderId);
        assertThat(firstOffer.getRiderId().toString()).isEqualTo(rider1Id);

        // Expire first offer and trigger scheduler -> should move to rider2
        firstOffer.setExpiresAt(Instant.now().minusSeconds(5));
        offerDao.save(firstOffer);
        offerExpiryScheduler.expireStaleOffers();

        DispatchOfferEntity secondOffer = waitForActiveOfferForRider(orderId, UUID.fromString(rider2Id));
        assertThat(secondOffer.getStatus()).isEqualTo(OfferStatus.ACTIVE);

        String offersResp = mockMvc.perform(get("/api/riders/" + rider2Id + "/offers")
                        .header("Authorization", "Bearer " + rider2Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(offersResp).get("offers")).isNotEmpty();
    }

    private DispatchOfferEntity waitForActiveOffer(UUID orderId) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            var opt = offerDao.findActiveOfferByOrderId(orderId, Instant.now());
            if (opt.isPresent()) {
                return opt.get();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Timed out waiting for active offer for order " + orderId);
    }

    private DispatchOfferEntity waitForActiveOfferForRider(UUID orderId, UUID riderId) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            List<DispatchOfferEntity> offers = offerDao.findByOrderId(orderId);
            for (DispatchOfferEntity offer : offers) {
                if (offer.getRiderId().equals(riderId) && offer.getStatus() == OfferStatus.ACTIVE) {
                    return offer;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Timed out waiting for active offer for rider " + riderId);
    }
}
