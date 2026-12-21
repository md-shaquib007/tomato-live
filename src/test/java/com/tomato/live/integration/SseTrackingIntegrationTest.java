package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SseTrackingIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void authorizedCustomerReceivesInitialSseEventAndUnauthorizedIsRejected() throws Exception {
        String actorsJson = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"riders": 0, "restaurants": 1, "customers": 2, "near": {"lat": 12.9716, "lng": 77.5946}}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        String restaurantId = actors.get("restaurants").get(0).get("id").asText();
        String customer1Token = actors.get("customers").get(0).get("token").asText();
        String customer2Token = actors.get("customers").get(1).get("token").asText();

        String orderJson = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customer1Token)
                        .header("Idempotency-Key", "sse-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurant_id": "%s",
                                  "items": [{"name": "Salad", "quantity": 1, "unit_price": 9.00}],
                                  "delivery_address": {"line1": "Park Rd", "latitude": 12.97, "longitude": 77.59}
                                }
                                """.formatted(restaurantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String orderId = objectMapper.readTree(orderJson).get("id").asText();

        // Unauthorized customer rejected
        mockMvc.perform(get("/api/orders/" + orderId + "/track")
                        .header("Authorization", "Bearer " + customer2Token))
                .andExpect(status().isForbidden());

        // Authorized customer connects and gets initial order-status event
        MvcResult sseResult = mockMvc.perform(get("/api/orders/" + orderId + "/track")
                        .header("Authorization", "Bearer " + customer1Token))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = sseResult.getResponse().getContentAsString();
        assertThat(body).contains("event:order-status");
        assertThat(body).contains(orderId);
    }
}
