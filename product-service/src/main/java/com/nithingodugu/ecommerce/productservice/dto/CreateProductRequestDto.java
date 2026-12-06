package com.nithingodugu.ecommerce.productservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateProductRequestDto(
        @NotBlank(message = "Product name is required")
        @Size(max = 200, message = "Product name must not exceed 200 characters")
        String name,

        @Size(max = 255, message = "Description must not exceed 255 characters")
        String description,

        @Size(max = 2048, message = "Image URL must not exceed 2048 characters")
        @Pattern(regexp = "^$|https?://.+", message = "Image URL must use http or https")
        String image,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be at least 0.01")
        @Digits(integer = 12, fraction = 2, message = "Price must have at most 12 integer digits and 2 decimals")
        BigDecimal price,

        @NotBlank(message = "Category is required")
        @Size(max = 255, message = "Category must not exceed 255 characters")
        String category,

        @NotNull(message = "Available quantity is required")
        @PositiveOrZero(message = "Available quantity cannot be negative")
        Integer availableQuantity
) {}
