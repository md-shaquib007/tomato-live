package com.tomato.live.service;

public interface PasswordResetNotifier {
    void sendResetToken(String email, String rawToken);
}
