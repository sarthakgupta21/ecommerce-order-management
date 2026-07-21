package com.example.ecommerce.common.exception;

import org.springframework.http.HttpStatus;

/** Used for state conflicts such as insufficient stock, invalid status transitions, or duplicate codes. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
