package com.nithingodugu.ecommerce.orderservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
@org.springframework.test.context.ActiveProfiles("schema-test")
@org.springframework.boot.test.context.SpringBootTest(classes=SchemaIT.Config.class,webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","spring.jpa.hibernate.ddl-auto=validate","spring.sql.init.mode=never","management.tracing.enabled=false"})
class SchemaIT {
 @org.springframework.context.annotation.Configuration
 @org.springframework.context.annotation.Profile("schema-test")
 @org.springframework.boot.autoconfigure.EnableAutoConfiguration
 @org.springframework.boot.persistence.autoconfigure.EntityScan({"com.nithingodugu.ecommerce.orderservice.domain.entity","com.nithingodugu.ecommerce.orderservice.outbox.entity"})
 @org.springframework.data.jpa.repository.config.EnableJpaRepositories({"com.nithingodugu.ecommerce.orderservice.repository","com.nithingodugu.ecommerce.orderservice.outbox.repository"})
 @org.springframework.context.annotation.Import({com.nithingodugu.ecommerce.orderservice.service.impl.OrderServiceImpl.class,com.nithingodugu.ecommerce.orderservice.config.TransactionLocks.class,com.nithingodugu.ecommerce.orderservice.config.EventJsonConfig.class,com.nithingodugu.ecommerce.orderservice.scheduler.OutboxWorker.class,com.nithingodugu.ecommerce.orderservice.config.Inbox.class})
 static class Config {
 @org.springframework.context.annotation.Bean com.nithingodugu.ecommerce.orderservice.outbox.publisher.KafkaEventPublisher publisher(){return org.mockito.Mockito.mock(com.nithingodugu.ecommerce.orderservice.outbox.publisher.KafkaEventPublisher.class);}
 @org.springframework.context.annotation.Bean com.nithingodugu.ecommerce.orderservice.service.impl.RemoteOperations remote(){return org.mockito.Mockito.mock(com.nithingodugu.ecommerce.orderservice.service.impl.RemoteOperations.class);} }
 static org.testcontainers.containers.PostgreSQLContainer<?> database;
 @org.springframework.test.context.DynamicPropertySource
 static void database(org.springframework.test.context.DynamicPropertyRegistry registry){
  String url=System.getenv("TEST_DATABASE_URL");
  if(url==null){database=new org.testcontainers.containers.PostgreSQLContainer<>("postgres:16.10");database.start();url=database.getJdbcUrl();registry.add("spring.datasource.username",database::getUsername);registry.add("spring.datasource.password",database::getPassword);}
  else{url=url.substring(0,url.lastIndexOf('/')+1)+"order_service_test";registry.add("spring.datasource.username",()->"ecommerce");registry.add("spring.datasource.password",()->"");}
  String jdbcUrl=url;registry.add("spring.datasource.url",()->jdbcUrl);
 }
 @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @Test void migrationsMatchTheEntityModel(){assertTrue(jdbc.queryForObject("select count(*) from flyway_schema_history where success=true",Integer.class)>0);}

 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.orderservice.service.OrderService service;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.orderservice.service.impl.RemoteOperations remote;
 @Test void retriesReturnOneOrderAndRejectChangedPayload(){
  org.mockito.Mockito.when(remote.getPricing(org.mockito.ArgumentMatchers.any())).thenReturn(new com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse(com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus.VERIFIED,"ok",java.util.List.of(new com.nithingodugu.ecommerce.common.contract.product.ProductPriceDetail("P","Product",1,new java.math.BigDecimal("12.34"),new java.math.BigDecimal("12.34"))),new java.math.BigDecimal("12.34")));
  org.mockito.Mockito.when(remote.reserveInventory(org.mockito.ArgumentMatchers.any())).thenReturn(new com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResponse(com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResult.SUCCESS,"ok"));
  var request=new com.nithingodugu.ecommerce.orderservice.dto.CreateOrderRequest(java.util.List.of(new com.nithingodugu.ecommerce.orderservice.dto.OrderItemRequest("P",1)),"same-key",null);
  var first=service.createOrder("user",request);var retry=service.createOrder("user",request);assertEquals(first.orderId(),retry.orderId());assertEquals(1,service.getMyOrders("user").size());
  assertThrows(IllegalStateException.class,()->service.createOrder("user",new com.nithingodugu.ecommerce.orderservice.dto.CreateOrderRequest(java.util.List.of(new com.nithingodugu.ecommerce.orderservice.dto.OrderItemRequest("P",2)),"same-key",null)));
  service.cancelOrder("user",first.orderId());service.processPaymentSuccessOrder(first.orderId());assertEquals("CANCELLED",service.getOrder("user",first.orderId()).status());
  assertThrows(com.nithingodugu.ecommerce.orderservice.exceptions.OrderNotFoundException.class,()->service.getOrder("another-user",first.orderId()));
 }

}
