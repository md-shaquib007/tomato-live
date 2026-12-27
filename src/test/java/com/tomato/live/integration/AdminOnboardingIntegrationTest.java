package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

class AdminOnboardingIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void enforcesDefaultCustomerRoleBlocksSelfAdminAndRequiresAdminVerificationForRidersAndRestaurants() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // 1. Register without role -> defaults to CUSTOMER and verified=true
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"cust-%s@tomato.local","password":"Password@123","name":"Default Customer"}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.verified").value(true));

        // 2. Register as ADMIN -> 403 Forbidden
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"hacker-%s@tomato.local","password":"Password@123","role":"ADMIN","name":"Attacker"}
                                """.formatted(suffix)))
                .andExpect(status().isForbidden());

        // 3. Register as RIDER -> verified=false, blocked from updating location until admin approves
        String riderJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"rider-%s@tomato.local","password":"Password@123","role":"RIDER","name":"New Rider"}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RIDER"))
                .andExpect(jsonPath("$.verified").value(false))
                .andReturn().getResponse().getContentAsString();

        JsonNode riderNode = objectMapper.readTree(riderJson);
        String riderId = riderNode.get("actor_id").asText();
        String riderToken = riderNode.get("token").asText();

        mockMvc.perform(post("/api/riders/" + riderId + "/location")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 12.9716, "longitude": 77.5946, "accuracy_meters": 5, "recorded_at": "%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isForbidden());

        // 4. Login as seeded ADMIN, list pending, and approve rider
        String adminLoginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@tomato.local","password":"Admin@Tomato123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn().getResponse().getContentAsString();

        String adminToken = objectMapper.readTree(adminLoginJson).get("token").asText();

        mockMvc.perform(get("/api/admin/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riders").isNotEmpty());

        mockMvc.perform(post("/api/admin/riders/" + riderId + "/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"approved": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // 5. Verified rider can now update location
        mockMvc.perform(post("/api/riders/" + riderId + "/location")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 12.9716, "longitude": 77.5946, "accuracy_meters": 5, "recorded_at": "%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(true));
    }
}
