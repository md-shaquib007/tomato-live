package com.tomato.live.service;

import com.tomato.live.dto.AuthDtos.AuthResponse;
import com.tomato.live.dto.AuthDtos.LoginRequest;
import com.tomato.live.dto.AuthDtos.RegisterRequest;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
}
