package com.nithingodugu.ecommerce.cartservice.exceptions;

import com.nithingodugu.ecommerce.common.dto.ApiError;
import com.nithingodugu.ecommerce.common.exceptions.InvalidProductException;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({CartNotFoundException.class, ItemNotFoundException.class})
    public ResponseEntity<ApiError> handleNotFound(RuntimeException ex) {
        log.warn("Cart resource not found", kv("error", ex.getMessage()));
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, "Resource not found", null);
    }

    @ExceptionHandler({IllegalArgumentException.class, InvalidProductException.class})
    public ResponseEntity<ApiError> handleBadRequest(RuntimeException ex) {
        log.warn("Invalid cart request", kv("error", ex.getMessage()));
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleMalformedBody(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body", kv("error", ex.getMessage()));
        return buildError(HttpStatus.BAD_REQUEST, "Malformed request payload", null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiError.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(err -> ApiError.FieldError.builder()
                        .field(err.getField())
                        .message(err.getDefaultMessage())
                        .rejectedValue(err.getRejectedValue())
                        .build())
                .toList();

        String message = fieldErrors.isEmpty()
                ? "Invalid request"
                : fieldErrors.get(0).field() + ": " + fieldErrors.get(0).message();

        log.warn("Cart validation failed", kv("error", message));
        return buildError(HttpStatus.BAD_REQUEST, message, fieldErrors);
    }

    @ExceptionHandler({IllegalStateException.class, OptimisticLockingFailureException.class})
    public ResponseEntity<ApiError> handleConflict(Exception ex) {
        String message = ex instanceof IllegalStateException
                ? ex.getMessage()
                : "Request conflicts with current cart state";
        log.warn("Cart conflict", kv("error", ex.getMessage()));
        return buildError(HttpStatus.CONFLICT, message, null);
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ApiError> handleFeign(FeignException ex) {
        int code = ex.status();
        if (code == 400) {
            return buildError(HttpStatus.BAD_REQUEST, "Downstream rejected request", null);
        }
        if (code == 404) {
            return buildError(HttpStatus.NOT_FOUND, "Requested item not found", null);
        }
        if (code == 409) {
            return buildError(HttpStatus.CONFLICT, "Requested items are unavailable or out of stock", null);
        }
        log.error("Downstream service failure", kv("status", code), kv("error", ex.getMessage()), ex);
        return buildError(HttpStatus.SERVICE_UNAVAILABLE, "Dependent service unavailable", null);
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<ApiError> handleServiceUnavailable(ServiceUnavailableException ex) {
        log.warn("Dependent service unavailable", kv("error", ex.getMessage()));
        return buildError(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), null);
    }

    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    public ResponseEntity<ApiError> handleForbidden(Exception ex) {
        log.warn("Access denied", kv("error", ex.getMessage()));
        return buildError(HttpStatus.FORBIDDEN, "Access denied", null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGeneric(Exception ex) {
        log.error("Unhandled cart service error", kv("error", ex.getMessage()), ex);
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
