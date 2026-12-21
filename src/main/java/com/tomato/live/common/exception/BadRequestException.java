package com.tomato.live.common.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends TomatoException {
    public BadRequestException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message);
    }
}
