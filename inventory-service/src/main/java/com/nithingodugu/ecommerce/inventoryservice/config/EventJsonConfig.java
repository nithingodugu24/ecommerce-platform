package com.nithingodugu.ecommerce.inventoryservice.config;
@org.springframework.context.annotation.Configuration
public class EventJsonConfig {
 @org.springframework.context.annotation.Bean
 public com.fasterxml.jackson.databind.ObjectMapper eventObjectMapper() {
  return new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
 }
}
