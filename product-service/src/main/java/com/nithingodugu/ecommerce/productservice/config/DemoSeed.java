package com.nithingodugu.ecommerce.productservice.config;

import com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto;
import com.nithingodugu.ecommerce.productservice.repository.ProductRepository;
import com.nithingodugu.ecommerce.productservice.service.ProductService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DemoSeed {

    @Bean
    public CommandLineRunner seedCatalog(ProductRepository products, ProductService service) {
        return args -> {
            if (products.count() != 0) {
                return;
            }
            service.createProduct(new CreateProductRequestDto(
                    "Studio Headphones",
                    "Over-ear wireless headphones with balanced acoustic tuning",
                    null,
                    new BigDecimal("2499.00"),
                    "Electronics",
                    25
            ));
            service.createProduct(new CreateProductRequestDto(
                    "Everyday Backpack",
                    "Water-resistant commuter backpack with padded laptop compartment",
                    null,
                    new BigDecimal("1299.00"),
                    "Fashion",
                    10
            ));
        };
    }
}
