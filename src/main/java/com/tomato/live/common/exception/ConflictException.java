package com.tomato.live.common.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends TomatoException {
    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
