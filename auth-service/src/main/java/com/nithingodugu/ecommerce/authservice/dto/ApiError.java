package com.nithingodugu.ecommerce.authservice.dto;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record ApiError(
        int status,
        String message,
        List<FieldError> errors,
        Instant timestamp
) {
    @Builder
    public record FieldError(
            String field,
            String message,
            Object rejectedValue
    ) {}
}
