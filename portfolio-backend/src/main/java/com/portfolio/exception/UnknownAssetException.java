package com.portfolio.exception;

/** The stock or cryptocurrency is not in the list of known ones. Answered with 400. */
public class UnknownAssetException extends RuntimeException {

    public UnknownAssetException(String message) {
        super(message);
    }
}
