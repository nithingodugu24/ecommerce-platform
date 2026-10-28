package com.nithingodugu.ecommerce.paymentservice.config;
@org.springframework.context.annotation.Configuration
public class BusinessMetrics {
 @org.springframework.context.annotation.Bean
 public io.micrometer.core.instrument.binder.MeterBinder commerceMeterBinder(org.springframework.jdbc.core.JdbcTemplate jdbc){return registry->{
  registry.gauge("commerce.outbox.pending",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from outbox_events where status='PENDING'",Double.class));
  registry.gauge("commerce.outbox.failed",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from outbox_events where status='FAILED'",Double.class));
  registry.gauge("commerce.outbox.oldest.seconds",java.util.List.of(),jdbc,db->db.queryForObject("select coalesce(extract(epoch from now()-min(created_at)),0) from outbox_events where status='PENDING'",Double.class));
  registry.gauge("commerce.refunds.pending",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from payments where status='REFUND_PENDING'",Double.class));
  registry.gauge("commerce.refunds.failed",java.util.List.of(),jdbc,db->db.queryForObject("select count(*) from payments where status='REFUND_FAILED'",Double.class));
 };}
}
