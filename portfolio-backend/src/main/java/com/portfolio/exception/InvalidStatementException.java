package com.portfolio.exception;

/** An uploaded statement cannot be used. The message is shown to the user and never quotes the file. Answered with 400. */
public class InvalidStatementException extends RuntimeException {

    public InvalidStatementException(String message) {
        super(message);
    }
}
