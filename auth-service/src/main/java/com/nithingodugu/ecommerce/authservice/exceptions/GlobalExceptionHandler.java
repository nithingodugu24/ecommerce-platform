package com.nithingodugu.ecommerce.authservice.exceptions;

import com.nithingodugu.ecommerce.authservice.dto.ApiError;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestCookieException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(UserNotFoundException ex) {
        log.warn("Resource not found", kv("error", ex.getMessage()));
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, "Resource not found", null);
    }

    @ExceptionHandler({EmailAlreadyExistsException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ApiError> handleConflict(Exception ex) {
        String message = ex instanceof EmailAlreadyExistsException
                ? ex.getMessage()
                : "Request conflicts with existing data";
        log.warn("Conflict", kv("error", ex.getMessage()));
        return buildError(HttpStatus.CONFLICT, message, null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Bad request", kv("error", ex.getMessage()));
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body", kv("error", ex.getMessage()));
        return buildError(HttpStatus.BAD_REQUEST, "Malformed request payload", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return buildError(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed", null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiError.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(err -> ApiError.FieldError.builder()
                        .field(err.getField())
                        .message(err.getDefaultMessage())
                        .rejectedValue("password".equalsIgnoreCase(err.getField())
                                || "oldPassword".equalsIgnoreCase(err.getField())
                                || "newPassword".equalsIgnoreCase(err.getField())
                                ? "[REDACTED]"
                                : err.getRejectedValue())
                        .build())
                .toList();

        String message = fieldErrors.isEmpty()
                ? "Validation failed"
                : fieldErrors.get(0).field() + ": " + fieldErrors.get(0).message();

        log.warn("Validation failed", kv("error", message));
        return buildError(HttpStatus.BAD_REQUEST, message, fieldErrors);
    }

    @ExceptionHandler({BadCredentialsException.class, MissingRequestCookieException.class})
    public ResponseEntity<ApiError> handleUnauthorized(Exception ex) {
        String message = ex instanceof MissingRequestCookieException
                ? "Refresh token cookie is missing"
                : ex.getMessage();
        log.warn("Authentication failed", kv("error", message));
        return buildError(HttpStatus.UNAUTHORIZED, message, null);
    }

    @ExceptionHandler({DisabledException.class, AccessDeniedException.class, AuthorizationDeniedException.class})
    public ResponseEntity<ApiError> handleForbidden(Exception ex) {
        String message = ex instanceof DisabledException ? ex.getMessage() : "Access denied";
        log.warn("Access denied", kv("error", ex.getMessage()));
        return buildError(HttpStatus.FORBIDDEN, message, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGeneric(Exception ex) {
        log.error("Unhandled exception", kv("error", ex.getMessage()), ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", null);
    }

    private ResponseEntity<ApiError> buildError(
            HttpStatus status,
            String message,
            List<ApiError.FieldError> errors
    ) {
        ApiError error = ApiError.builder()
                .status(status.value())
                .message(message)
                .errors(errors)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(status).body(error);
    }
}
