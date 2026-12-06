package com.nithingodugu.ecommerce.orderservice.config;

import io.micrometer.core.instrument.binder.MeterBinder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

@Slf4j
@Configuration
public class BusinessMetrics {

    @Bean
    public MeterBinder commerceMeterBinder(JdbcTemplate jdbc) {
        return registry -> {
            registry.gauge("commerce.outbox.pending", List.of(), jdbc,
                    db -> safeQuery(db, "select count(*) from outbox_events where status='PENDING'"));
            registry.gauge("commerce.outbox.failed", List.of(), jdbc,
                    db -> safeQuery(db, "select count(*) from outbox_events where status='FAILED'"));
            registry.gauge("commerce.outbox.oldest.seconds", List.of(), jdbc,
                    db -> safeQuery(db, "select coalesce(extract(epoch from now()-min(created_at)),0) from outbox_events where status='PENDING'"));
            registry.gauge("commerce.orders.pending", List.of(), jdbc,
                    db -> safeQuery(db, "select count(*) from orders where order_status='PENDING'"));
            registry.gauge("commerce.orders.confirmed", List.of(), jdbc,
                    db -> safeQuery(db, "select count(*) from orders where order_status='CONFIRMED'"));
            registry.gauge("commerce.orders.cancelled", List.of(), jdbc,
                    db -> safeQuery(db, "select count(*) from orders where order_status='CANCELLED'"));
        };
    }

    private double safeQuery(JdbcTemplate jdbc, String sql) {
        try {
            Double value = jdbc.queryForObject(sql, Double.class);
            return value != null ? value : 0.0;
        } catch (Exception ex) {
            log.debug("Failed to collect order metric: {}", ex.getMessage());
            return Double.NaN;
        }
    }
}
