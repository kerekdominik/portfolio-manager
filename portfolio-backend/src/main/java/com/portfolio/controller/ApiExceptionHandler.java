package com.portfolio.controller;

import com.portfolio.exception.ConflictException;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.exception.UnknownAssetException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Answers every refused request with {@code {"error": "<reason>"}}, which the frontend shows as it is.
 * Unexpected exceptions are deliberately not handled: Spring logs them and answers 500 without details.
 */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Object> notFound(NotFoundException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Object> conflict(ConflictException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(InvalidStatementException.class)
    public ResponseEntity<Object> invalidStatement(InvalidStatementException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(UnknownAssetException.class)
    public ResponseEntity<Object> unknownAsset(UnknownAssetException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(ExternalApiException.class)
    public ResponseEntity<Object> providerFailed(ExternalApiException e) {
        log.warn("A price provider failed", e);
        return error(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        return error(status, e.getAllErrors().stream()
                .map(DefaultMessageSourceResolvable::getDefaultMessage)
                .sorted()
                .collect(Collectors.joining(". ")));
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e, HttpHeaders headers,
                                                                          HttpStatusCode status, WebRequest request) {
        return error(status, "The file is larger than 1 MB");
    }

    /** Everything Spring itself refuses, such as unreadable JSON, and {@code ResponseStatusException}. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problemOf(e, body);
        String reason = problem == null || problem.getDetail() == null ? "Request failed" : problem.getDetail();
        return ResponseEntity.status(status).headers(headers).body(Map.of("error", reason));
    }

    private static ProblemDetail problemOf(Exception e, Object body) {
        if (body instanceof ProblemDetail detail) {
            return detail;
        }
        return e instanceof ErrorResponse response ? response.getBody() : null;
    }

    private static ResponseEntity<Object> error(HttpStatusCode status, String reason) {
        return ResponseEntity.status(status).body(Map.of("error", reason));
    }
}
