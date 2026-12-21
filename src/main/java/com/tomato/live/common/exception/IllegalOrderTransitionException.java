package com.tomato.live.common.exception;

import org.springframework.http.HttpStatus;

public class IllegalOrderTransitionException extends TomatoException {
    public IllegalOrderTransitionException(String message) {
        super(HttpStatus.CONFLICT, "ILLEGAL_ORDER_TRANSITION", message);
    }
}
