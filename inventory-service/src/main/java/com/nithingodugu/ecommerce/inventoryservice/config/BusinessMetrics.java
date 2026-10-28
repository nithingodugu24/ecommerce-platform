package com.nithingodugu.ecommerce.inventoryservice.config;
@org.springframework.context.annotation.Configuration
public class BusinessMetrics {
 @org.springframework.context.annotation.Bean
 public io.micrometer.core.instrument.binder.MeterBinder commerceMeterBinder(org.springframework.jdbc.core.JdbcTemplate jdbc){return registry->{
  registry.gauge("commerce.inventory.available",java.util.List.of(),jdbc,db->db.queryForObject("select coalesce(sum(available_quantity),0) from inventory",Double.class));
  registry.gauge("commerce.inventory.reserved",java.util.List.of(),jdbc,db->db.queryForObject("select coalesce(sum(reserved_quantity),0) from inventory",Double.class));
 };}
}
