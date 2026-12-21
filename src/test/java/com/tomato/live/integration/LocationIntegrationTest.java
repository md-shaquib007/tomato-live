package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.riders.dao.RiderLocationDao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LocationIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RiderLocationDao riderLocationDao;

    @Test
    void storesLocationInRedisGeoAndRejectsUnauthorizedUpdate() throws Exception {
        String actorsJson = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"riders": 2, "restaurants": 0, "customers": 0, "near": {"lat": 12.9716, "lng": 77.5946}}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode actors = objectMapper.readTree(actorsJson);
        String rider1Id = actors.get("riders").get(0).get("id").asText();
        String rider1Token = actors.get("riders").get(0).get("token").asText();
        String rider2Id = actors.get("riders").get(1).get("id").asText();

        // Authorized update
        mockMvc.perform(post("/api/riders/" + rider1Id + "/location")
                        .header("Authorization", "Bearer " + rider1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 12.9721, "longitude": 77.5950, "accuracy_meters": 8, "recorded_at": "%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isOk());

        var nearby = riderLocationDao.findNearbyRiders(12.9720, 77.5950, 1000);
        assertThat(nearby.stream().map(c -> c.riderId().toString())).contains(rider1Id);

        // Unauthorized update of rider2 by rider1
        mockMvc.perform(post("/api/riders/" + rider2Id + "/location")
                        .header("Authorization", "Bearer " + rider1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 12.9721, "longitude": 77.5950, "accuracy_meters": 8, "recorded_at": "%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isForbidden());
    }
}
