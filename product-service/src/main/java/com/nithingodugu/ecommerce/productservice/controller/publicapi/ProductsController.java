package com.nithingodugu.ecommerce.productservice.controller.publicapi;

import com.nithingodugu.ecommerce.productservice.dto.PageResponse;
import com.nithingodugu.ecommerce.productservice.dto.ProductResponseDto;
import com.nithingodugu.ecommerce.productservice.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/products")
@RequiredArgsConstructor
public class ProductsController {

    private final ProductService productService;

    @GetMapping("")
    public ResponseEntity<PageResponse<ProductResponseDto>> getProducts(
            Pageable pageable,
            @RequestParam(defaultValue = "") String category
    ) {
        return ResponseEntity.ok(productService.findPublic(category, "", pageable));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponseDto> getProduct(@PathVariable String productId) {
        return ResponseEntity.ok(productService.getProductById(productId));
    }

    @GetMapping("/search/{name}")
    public ResponseEntity<PageResponse<ProductResponseDto>> getProductsByName(
            @PathVariable String name,
            Pageable pageable,
            @RequestParam(defaultValue = "") String category
    ) {
        return ResponseEntity.ok(productService.findPublic(category, name, pageable));
    }
}
