package com.nithingodugu.ecommerce.productservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class PricingTest {
 @Test void duplicateLinesUseExactDecimalPrices(){
  var repository=mock(com.nithingodugu.ecommerce.productservice.repository.ProductRepository.class);
  var product=new com.nithingodugu.ecommerce.productservice.domain.entity.Product();product.setProductId("P");product.setName("Product");product.setActive(true);product.setPrice(new java.math.BigDecimal("10.05"));
  when(repository.findByProductIdIn(java.util.Set.of("P"))).thenReturn(java.util.List.of(product));
  var service=new com.nithingodugu.ecommerce.productservice.service.impl.ProductServiceImpl(repository,mock(com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository.class),mock(com.nithingodugu.ecommerce.productservice.util.IdGenerator.class),new com.fasterxml.jackson.databind.ObjectMapper());
  var response=service.quote(new com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest(java.util.List.of(new com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem("P",1),new com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem("P",2))));
  assertEquals(new java.math.BigDecimal("30.15"),response.totalAmount());assertEquals(1,response.items().size());assertEquals(3,response.items().get(0).quantity());
 }
 @Test void invalidCatalogInputsHaveRealConstraints(){
  try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){
   var invalid=new com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto("",null,null,new java.math.BigDecimal("0.00"),"",-1);
   var fields=factory.getValidator().validate(invalid).stream().map(v->v.getPropertyPath().toString()).collect(java.util.stream.Collectors.toSet());
   assertTrue(fields.containsAll(java.util.Set.of("name","price","category","availableQuantity")));
  }
 }
}
