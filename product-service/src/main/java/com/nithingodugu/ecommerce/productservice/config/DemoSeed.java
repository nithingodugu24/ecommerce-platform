package com.nithingodugu.ecommerce.productservice.config;
@org.springframework.context.annotation.Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="app.seed.enabled",havingValue="true")
public class DemoSeed {
 @org.springframework.context.annotation.Bean org.springframework.boot.CommandLineRunner seedCatalog(com.nithingodugu.ecommerce.productservice.repository.ProductRepository products,com.nithingodugu.ecommerce.productservice.service.ProductService service){return args->{
  if(products.count()!=0)return;
  service.createProduct(new com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto("Studio headphones","Over-ear headphones for everyday listening",null,new java.math.BigDecimal("2499.00"),"Electronics",25));
  service.createProduct(new com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto("Everyday backpack","Durable day bag",null,new java.math.BigDecimal("1299.00"),"Fashion",10));
 };}
}
