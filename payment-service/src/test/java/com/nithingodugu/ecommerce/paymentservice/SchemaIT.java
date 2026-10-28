package com.nithingodugu.ecommerce.paymentservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
@org.springframework.test.context.ActiveProfiles("schema-test")
@org.springframework.boot.test.context.SpringBootTest(classes=SchemaIT.Config.class,webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","spring.jpa.hibernate.ddl-auto=validate","spring.sql.init.mode=never","management.tracing.enabled=false"})
class SchemaIT {
 @org.springframework.context.annotation.Configuration
 @org.springframework.context.annotation.Profile("schema-test")
 @org.springframework.boot.autoconfigure.EnableAutoConfiguration
 @org.springframework.boot.persistence.autoconfigure.EntityScan({"com.nithingodugu.ecommerce.paymentservice.domain.entity","com.nithingodugu.ecommerce.paymentservice.outbox.entity"})
 @org.springframework.data.jpa.repository.config.EnableJpaRepositories({"com.nithingodugu.ecommerce.paymentservice.repository","com.nithingodugu.ecommerce.paymentservice.outbox.repository"})

 @org.springframework.context.annotation.Import({com.nithingodugu.ecommerce.paymentservice.service.impl.PaymentServiceImpl.class,com.nithingodugu.ecommerce.paymentservice.config.TransactionLocks.class,com.nithingodugu.ecommerce.paymentservice.config.Inbox.class,com.nithingodugu.ecommerce.paymentservice.config.EventJsonConfig.class})
 static class Config {
  @org.springframework.context.annotation.Bean com.nithingodugu.ecommerce.paymentservice.client.OrderClient client(){return org.mockito.Mockito.mock(com.nithingodugu.ecommerce.paymentservice.client.OrderClient.class);}
  @org.springframework.context.annotation.Bean com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider stripe(){return org.mockito.Mockito.mock(com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider.class);}
 }

 static org.testcontainers.containers.PostgreSQLContainer<?> database;
 @org.springframework.test.context.DynamicPropertySource
 static void database(org.springframework.test.context.DynamicPropertyRegistry registry){
  String url=System.getenv("TEST_DATABASE_URL");
  if(url==null){database=new org.testcontainers.containers.PostgreSQLContainer<>("postgres:16.10");database.start();url=database.getJdbcUrl();registry.add("spring.datasource.username",database::getUsername);registry.add("spring.datasource.password",database::getPassword);}
  else{url=url.substring(0,url.lastIndexOf('/')+1)+"payment_service_test";registry.add("spring.datasource.username",()->"ecommerce");registry.add("spring.datasource.password",()->"");}
  String jdbcUrl=url;registry.add("spring.datasource.url",()->jdbcUrl);
 }
 @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @Test void migrationsMatchTheEntityModel(){assertTrue(jdbc.queryForObject("select count(*) from flyway_schema_history where success=true",Integer.class)>0);}


 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.paymentservice.service.impl.PaymentServiceImpl service;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.paymentservice.repository.PaymentRespository payments;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.paymentservice.client.OrderClient client;
 @org.springframework.beans.factory.annotation.Autowired com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider stripe;
 @org.springframework.beans.factory.annotation.Autowired com.fasterxml.jackson.databind.ObjectMapper mapper;
 @Test void latePaymentAfterCancellationIsRefundedOnce() throws Exception {
  jdbc.execute("truncate payments,outbox_events,processed_events restart identity");
  org.mockito.Mockito.when(client.getOrderDetails("owner","order")).thenReturn(new com.nithingodugu.ecommerce.common.contract.order.OrderDetailsResponse(com.nithingodugu.ecommerce.common.contract.order.OrderDetailsStatus.SUCCESS,"PENDING",new java.math.BigDecimal("12.34"),"PENDING"));
  org.mockito.Mockito.when(stripe.checkout(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any())).thenReturn(mapper.readTree("{\"id\":\"cs_test_1\",\"url\":\"https://checkout.stripe.com/test\"}"));
  var payment=service.pay("order","owner");assertEquals(payment.paymentId(),service.pay("order","owner").paymentId());assertThrows(IllegalArgumentException.class,()->service.getPayment(payment.paymentId(),"stranger"));
  var cancel=new com.nithingodugu.ecommerce.common.event.OrderCancelledEvent();cancel.setOrderId("order");cancel.setAmountPaid(new java.math.BigDecimal("12.34"));service.processRefund(cancel);
  var event=mapper.createObjectNode();event.put("id","evt_1");event.put("type","checkout.session.completed");var object=event.putObject("data").putObject("object");object.put("client_reference_id",payment.paymentId());object.put("id","cs_test_1");object.put("amount_total",1234);object.put("currency","inr");object.put("payment_status","paid");object.put("payment_intent","pi_1");
  org.mockito.Mockito.when(stripe.verify("body","signature")).thenReturn(event);service.handleProviderWebhook("body","signature");service.handleProviderWebhook("body","signature");
  assertEquals("REFUND_PENDING",payments.findByPaymentId(payment.paymentId()).orElseThrow().getStatus().name());
  org.mockito.Mockito.when(stripe.refund(payment.paymentId(),"pi_1")).thenReturn(mapper.readTree("{\"id\":\"re_1\",\"status\":\"succeeded\"}"));service.refundPending(payment.paymentId());service.refundPending(payment.paymentId());
  assertEquals("REFUNDED",payments.findByPaymentId(payment.paymentId()).orElseThrow().getStatus().name());org.mockito.Mockito.verify(stripe,org.mockito.Mockito.times(1)).refund(payment.paymentId(),"pi_1");
 }

 @Test void failedRefundCanStartOneNewAttempt() throws Exception {
  jdbc.execute("truncate payments,outbox_events,processed_events restart identity");
  var payment=new com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment();payment.setPaymentId("refund-payment");payment.setOrderId("refund-order");payment.setAmount(new java.math.BigDecimal("1.00"));payment.setStatus(com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus.REFUND_PENDING);payment.setProviderReference("pi_retry");payments.saveAndFlush(payment);
  org.mockito.Mockito.when(stripe.refund("refund-payment","pi_retry")).thenReturn(mapper.readTree("{\"id\":\"re_failed\",\"status\":\"failed\"}"));service.refundPending("refund-payment");assertEquals("REFUND_FAILED",payments.findByPaymentId("refund-payment").orElseThrow().getStatus().name());
  service.retryFailedRefund("refund-payment");
  org.mockito.Mockito.when(stripe.refund("refund-payment-retry-1","pi_retry")).thenReturn(mapper.readTree("{\"id\":\"re_succeeded\",\"status\":\"succeeded\"}"));service.refundPending("refund-payment");service.refundPending("refund-payment");
  assertEquals("REFUNDED",payments.findByPaymentId("refund-payment").orElseThrow().getStatus().name());org.mockito.Mockito.verify(stripe,org.mockito.Mockito.times(1)).refund("refund-payment-retry-1","pi_retry");
 }
}
