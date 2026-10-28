package com.nithingodugu.ecommerce.orderservice.config;
@org.springframework.context.annotation.Configuration
public class BusinessMetrics {
 @org.springframework.context.annotation.Bean
 public io.micrometer.core.instrument.binder.MeterBinder commerceMeterBinder(org.springframework.jdbc.core.JdbcTemplate jdbc){return registry->{
  registry.gauge("commerce.outbox.pending",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from outbox_events where status='PENDING'",Double.class));
  registry.gauge("commerce.outbox.failed",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from outbox_events where status='FAILED'",Double.class));
  registry.gauge("commerce.outbox.oldest.seconds",java.util.List.of(),jdbc,db->db.queryForObject("select coalesce(extract(epoch from now()-min(created_at)),0) from outbox_events where status='PENDING'",Double.class));
  registry.gauge("commerce.orders.pending",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from orders where order_status in ('PENDING','CREATED')",Double.class));
  registry.gauge("commerce.orders.confirmed",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from orders where order_status='CONFIRMED'",Double.class));
  registry.gauge("commerce.orders.cancelled",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from orders where order_status='CANCELLED'",Double.class));
 };}
}
