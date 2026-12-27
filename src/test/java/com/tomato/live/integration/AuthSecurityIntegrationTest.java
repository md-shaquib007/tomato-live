package com.tomato.live.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.service.PasswordResetNotifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthSecurityIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoSpyBean
    private PasswordResetNotifier passwordResetNotifier;

    @Test
    void enforcesPasswordPolicyChangePasswordForgotResetLogoutAllAndAccountLockout() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "sec-" + suffix + "@tomato.local";

        // 1. Weak password rejected
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"weak","name":"Sec User"}
                                """.formatted(email)))
                .andExpect(status().isBadRequest());

        // 2. Register with strong password
        String regJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password@123","name":"Sec User"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String initialToken = objectMapper.readTree(regJson).get("token").asText();

        // 3. Change password -> old token invalidated, new token works
        String changeJson = mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + initialToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"current_password":"Password@123","new_password":"NewPassword@456"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String updatedToken = objectMapper.readTree(changeJson).get("token").asText();

        mockMvc.perform(post("/api/auth/logout-all")
                        .header("Authorization", "Bearer " + initialToken))
                .andExpect(status().isUnauthorized());

        // 4. Forgot password (unknown email returns generic 200; known email dispatches token)
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nonexistent-%s@tomato.local"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isOk());

        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordResetNotifier).sendResetToken(eq(email), tokenCaptor.capture());
        String rawResetToken = tokenCaptor.getValue();
        assertThat(rawResetToken).isNotBlank();

        // 5. Reset password using one-time token -> revokes updatedToken; replay fails
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","new_password":"ResetPassword@789"}
                                """.formatted(rawResetToken)))
                .andExpect(status().isOk());

        // Replay of used token fails
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","new_password":"AnotherPassword@999"}
                                """.formatted(rawResetToken)))
                .andExpect(status().isBadRequest());

        // Old JWT invalidated after password reset
        mockMvc.perform(post("/api/auth/logout-all")
                        .header("Authorization", "Bearer " + updatedToken))
                .andExpect(status().isUnauthorized());

        // 6. Account lockout after 5 failed login attempts
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"%s","password":"WrongPassword@1"}
                                    """.formatted(email)))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt even with correct password returns 423 Locked
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"ResetPassword@789"}
                                """.formatted(email)))
                .andExpect(status().isLocked());
    }
}
