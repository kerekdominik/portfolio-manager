package com.portfolio.exception;

/** The request contradicts what is already stored. Answered with 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
