package com.nithingodugu.ecommerce.authservice.dto;

public record ChangePasswordRequest(
        @jakarta.validation.constraints.NotBlank String oldPassword,
        @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min=8,max=100) String newPassword
) {
}
