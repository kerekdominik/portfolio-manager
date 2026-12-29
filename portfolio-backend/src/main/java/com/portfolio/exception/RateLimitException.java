package com.portfolio.exception;

/** The provider refused because too many requests were made; asking again later will work. */
public class RateLimitException extends ExternalApiException {

    public RateLimitException(String message) {
        super(message);
    }
}
