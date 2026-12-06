package com.nithingodugu.ecommerce.productservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import com.nithingodugu.ecommerce.productservice.domain.entity.Product;
import com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto;
import com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.productservice.repository.ProductRepository;
import com.nithingodugu.ecommerce.productservice.service.impl.ProductServiceImpl;
import com.nithingodugu.ecommerce.productservice.util.IdGenerator;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PricingTest {

    @Test
    void duplicateLinesSumWithDecimalPrecisionAndRejectOverflow() {
        ProductRepository products = mock(ProductRepository.class);
        Product item = Product.builder()
                .productId("P1")
                .name("Cable")
                .price(new BigDecimal("19.95"))
                .category("Electronics")
                .active(true)
                .build();
        when(products.findByProductIdIn(Set.of("P1"))).thenReturn(List.of(item));

        ProductServiceImpl service = new ProductServiceImpl(
                products,
                mock(OutboxEventRepository.class),
                new IdGenerator(),
                new ObjectMapper()
        );

        ProductsPricingResponse quote = service.quote(new ProductsPricingRequest(List.of(
                new ProductPricingItem("P1", 2),
                new ProductPricingItem("P1", 3)
        )));

        assertEquals(ProductsPricingStatus.VERIFIED, quote.status());
        assertEquals(new BigDecimal("99.75"), quote.totalAmount());
        assertEquals(5, quote.items().get(0).quantity());

        assertThrows(IllegalArgumentException.class, () -> service.quote(new ProductsPricingRequest(List.of(
                new ProductPricingItem("P1", 6000),
                new ProductPricingItem("P1", 6000)
        ))));
    }

    @Test
    void invalidProductRequestsFailBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        CreateProductRequestDto negativePrice = new CreateProductRequestDto(
                "Cable", "desc", "https://example.test/img.png", new BigDecimal("-1.00"), "Electronics", 1
        );
        assertFalse(validator.validate(negativePrice).isEmpty());

        CreateProductRequestDto badImageScheme = new CreateProductRequestDto(
                "Cable", "desc", "javascript:alert(1)", new BigDecimal("10.00"), "Electronics", 1
        );
        assertFalse(validator.validate(badImageScheme).isEmpty());
    }
}
