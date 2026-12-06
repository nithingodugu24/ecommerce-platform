package com.nithingodugu.ecommerce.authservice.dto;

import com.nithingodugu.ecommerce.authservice.domain.enums.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(
        @NotNull(message = "Status is required")
        UserStatus status
) {}
