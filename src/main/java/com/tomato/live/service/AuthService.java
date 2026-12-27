package com.tomato.live.service;

import com.tomato.live.dto.AuthDtos.AuthResponse;
import com.tomato.live.dto.AuthDtos.ChangePasswordRequest;
import com.tomato.live.dto.AuthDtos.ForgotPasswordRequest;
import com.tomato.live.dto.AuthDtos.LoginRequest;
import com.tomato.live.dto.AuthDtos.MessageResponse;
import com.tomato.live.dto.AuthDtos.RegisterRequest;
import com.tomato.live.dto.AuthDtos.ResetPasswordRequest;
import com.tomato.live.security.AuthenticatedUser;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse changePassword(AuthenticatedUser caller, ChangePasswordRequest request);
    MessageResponse forgotPassword(ForgotPasswordRequest request);
    MessageResponse resetPassword(ResetPasswordRequest request);
    MessageResponse logoutAll(AuthenticatedUser caller);
}
