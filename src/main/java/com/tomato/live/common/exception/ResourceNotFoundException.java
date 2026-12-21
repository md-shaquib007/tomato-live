package com.tomato.live.common.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends TomatoException {
    public ResourceNotFoundException(String code, String message) {
        super(HttpStatus.NOT_FOUND, code, message);
    }
}
