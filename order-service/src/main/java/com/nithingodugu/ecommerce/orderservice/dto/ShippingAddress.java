package com.nithingodugu.ecommerce.orderservice.dto;
public record ShippingAddress(
 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=100) String name,
 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=30) String phone,
 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=15) String pincode,
 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=300) String street,
 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=100) String city) {}
