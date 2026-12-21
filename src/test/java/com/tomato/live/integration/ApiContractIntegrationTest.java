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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiContractIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TomatoProperties properties;

    @Test
    void verifiesExactResponseShapes() throws Exception {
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
                .andExpect(jsonPath("$.riders[0].id").exists())
                .andExpect(jsonPath("$.riders[0].token").exists())
                .andExpect(jsonPath("$.riders[0].capacity").value(2))
                .andExpect(jsonPath("$.restaurants[0].id").exists())
                .andExpect(jsonPath("$.restaurants[0].token").exists())
                .andExpect(jsonPath("$.customers[0].id").exists())
                .andExpect(jsonPath("$.customers[0].token").exists())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        String riderId = actors.get("riders").get(0).get("id").asText();
        String riderToken = actors.get("riders").get(0).get("token").asText();
        String restaurantId = actors.get("restaurants").get(0).get("id").asText();
        String customerToken = actors.get("customers").get(0).get("token").asText();

        mockMvc.perform(get("/api/riders/" + riderId + "/offers")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offers").isArray());

        String orderJson = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "contract-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurant_id": "%s",
                                  "items": [{"name": "Tomato Burger", "quantity": 2, "unit_price": 8.50}],
                                  "delivery_address": {"line1": "Main Street", "latitude": 12.9716, "longitude": 77.5946}
                                }
                                """.formatted(restaurantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String orderId = objectMapper.readTree(orderJson).get("id").asText();

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.total").value(25.00))
                .andExpect(jsonPath("$.payment_status").value("PENDING"))
                .andExpect(jsonPath("$.restaurant_id").value(restaurantId))
                .andExpect(jsonPath("$.customer_id").exists());

        String webhookBody = """
                {"id":"evt_contract_%s","type":"payment.succeeded","data":{"order_id":"%s","amount":25.00}}
                """.formatted(UUID.randomUUID(), orderId).trim();
        long ts = Instant.now().getEpochSecond();
        String sig = "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(
                properties.getPayment().getWebhookSecret(), ts + "." + webhookBody);

        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.order_id").value(orderId))
                .andExpect(jsonPath("$.payment_status").value("SUCCEEDED"));
    }
}
