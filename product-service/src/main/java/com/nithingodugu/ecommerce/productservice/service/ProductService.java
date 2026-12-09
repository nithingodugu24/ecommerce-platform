package com.nithingodugu.ecommerce.productservice.service;

import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto;
import com.nithingodugu.ecommerce.productservice.dto.EditProductRequestDto;
import com.nithingodugu.ecommerce.productservice.dto.PageResponse;
import com.nithingodugu.ecommerce.productservice.dto.ProductResponseDto;
import org.springframework.data.domain.Pageable;

public interface ProductService {

    ProductResponseDto createProduct(CreateProductRequestDto request);

    ProductResponseDto getProductById(String productId);

    PageResponse<ProductResponseDto> findPublic(String category, String name, Pageable pageable);

    PageResponse<ProductResponseDto> findAdmin(String category, String search, Boolean active, Pageable pageable);

    ProductResponseDto editProduct(String productId, EditProductRequestDto request);

    void deleteProduct(String productId);

    ProductsPricingResponse quote(ProductsPricingRequest request);
}
