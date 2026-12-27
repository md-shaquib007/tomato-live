package com.tomato.live.service.impl;

import com.tomato.live.service.PasswordResetNotifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

    @Override
    public void sendResetToken(String email, String rawToken) {
        // Never log raw reset tokens; in production wire an SMTP/SES/SendGrid provider here.
        log.info("Password reset token generated and queued for delivery to {}", email);
    }
}
