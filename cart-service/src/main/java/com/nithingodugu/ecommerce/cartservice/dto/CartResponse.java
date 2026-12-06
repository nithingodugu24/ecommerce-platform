package com.nithingodugu.ecommerce.cartservice.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(
        List<CartItemResponse> items,
        BigDecimal subtotal
) {}
