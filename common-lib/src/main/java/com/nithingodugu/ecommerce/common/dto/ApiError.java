package com.nithingodugu.ecommerce.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ApiError {

    private int status;
    private String message;
    private List<FieldError> errors;
    private Instant timestamp;

    @Builder
    public record FieldError(
            String field,
            String message,
            Object rejectedValue
    ) {}
}
