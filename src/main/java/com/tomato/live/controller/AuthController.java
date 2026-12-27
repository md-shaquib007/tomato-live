package com.tomato.live.controller;

import com.tomato.live.dto.AuthDtos.AuthResponse;
import com.tomato.live.dto.AuthDtos.ChangePasswordRequest;
import com.tomato.live.dto.AuthDtos.ForgotPasswordRequest;
import com.tomato.live.dto.AuthDtos.LoginRequest;
import com.tomato.live.dto.AuthDtos.MessageResponse;
import com.tomato.live.dto.AuthDtos.RegisterRequest;
import com.tomato.live.dto.AuthDtos.ResetPasswordRequest;
import com.tomato.live.security.AuthenticatedUser;
import com.tomato.live.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Registration, JWT login, password management, and session revocation")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user and actor profile (defaults to CUSTOMER)")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and issue JWT token")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/change-password")
    @Operation(summary = "Update password for the authenticated user and revoke prior JWTs")
    public ResponseEntity<AuthResponse> changePassword(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody ChangePasswordRequest request) {
        return ResponseEntity.ok(authService.changePassword(caller, request));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset token (enumeration-safe)")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password using a one-time reset token and revoke prior JWTs")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Revoke all active JWT sessions for the authenticated user")
    public ResponseEntity<MessageResponse> logoutAll(@AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(authService.logoutAll(caller));
    }
}
