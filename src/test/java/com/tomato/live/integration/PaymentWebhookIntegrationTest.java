package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.payments.service.PaymentSignatureVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentWebhookIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TomatoProperties properties;

    @Test
    void validWebhookUpdatesPaymentReplayIsIdempotentAndForgedIsRejected() throws Exception {
        String actorsJson = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"riders": 0, "restaurants": 1, "customers": 1, "near": {"lat": 12.9716, "lng": 77.5946}}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        String restaurantId = actors.get("restaurants").get(0).get("id").asText();
        String customerToken = actors.get("customers").get(0).get("token").asText();

        String orderJson = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "pay-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurant_id": "%s",
                                  "items": [{"name": "Pasta", "quantity": 1, "unit_price": 17.00}],
                                  "delivery_address": {"line1": "2nd Ave", "latitude": 12.97, "longitude": 77.59}
                                }
                                """.formatted(restaurantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String orderId = objectMapper.readTree(orderJson).get("id").asText();
        String eventId = "evt_" + UUID.randomUUID();
        String webhookBody = """
                {"id":"%s","type":"payment.succeeded","data":{"order_id":"%s","amount":25.00}}
                """.formatted(eventId, orderId).trim();

        long ts = Instant.now().getEpochSecond();
        String validSig = "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(
                properties.getPayment().getWebhookSecret(), ts + "." + webhookBody);

        // Forged signature rejected
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", "t=" + ts + ",v1=deadbeef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isUnauthorized());

        // Valid webhook succeeds
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.payment_status").value("SUCCEEDED"));

        // Replay is idempotent
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.payment_status").value("SUCCEEDED"));
    }
}
