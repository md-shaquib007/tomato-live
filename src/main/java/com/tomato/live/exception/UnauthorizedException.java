package com.tomato.live.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends TomatoException {
    public UnauthorizedException(String code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message);
    }
}
