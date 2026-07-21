package com.example.ecommerce.common.exception;

import org.springframework.http.HttpStatus;

/** Used for ownership violations that role-based checks alone don't cover (e.g. another customer's order). */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
