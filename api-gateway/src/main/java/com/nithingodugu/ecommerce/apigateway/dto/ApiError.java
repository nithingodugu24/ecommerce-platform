package com.nithingodugu.ecommerce.apigateway.dto;

import lombok.Builder;

import java.time.Instant;

@Builder
public record ApiError(
        int status,
        String message,
        Instant timestamp
) {}
