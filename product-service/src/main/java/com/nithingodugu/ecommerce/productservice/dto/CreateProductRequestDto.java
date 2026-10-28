package com.nithingodugu.ecommerce.productservice.dto;

public record CreateProductRequestDto(
        @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=200) String name,
        @jakarta.validation.constraints.Size(max=255) String description,
        @jakarta.validation.constraints.Size(max=2048) String image,
        @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.DecimalMin("0.01") @jakarta.validation.constraints.Digits(integer=12, fraction=2) java.math.BigDecimal price,
        @jakarta.validation.constraints.NotBlank String category,
        @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Integer availableQuantity
) {
}
