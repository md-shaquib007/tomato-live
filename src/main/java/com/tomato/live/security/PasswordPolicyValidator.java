package com.tomato.live.security;

import com.tomato.live.exception.BadRequestException;
import org.springframework.stereotype.Component;

@Component
public class PasswordPolicyValidator {

    public void validate(String password) {
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw new BadRequestException("WEAK_PASSWORD",
                    "Password must be between 8 and 128 characters");
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;

        for (char ch : password.toCharArray()) {
            if (Character.isUpperCase(ch)) hasUpper = true;
            else if (Character.isLowerCase(ch)) hasLower = true;
            else if (Character.isDigit(ch)) hasDigit = true;
            else hasSpecial = true;
        }

        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new BadRequestException("WEAK_PASSWORD",
                    "Password must contain uppercase, lowercase, digit, and special character");
        }
    }
}
