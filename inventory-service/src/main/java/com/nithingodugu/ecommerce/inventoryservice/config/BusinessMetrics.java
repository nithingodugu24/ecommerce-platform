package com.nithingodugu.ecommerce.inventoryservice.config;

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
            registry.gauge("commerce.inventory.available", List.of(), jdbc,
                    db -> safeQuery(db, "select coalesce(sum(available_quantity),0) from inventory where status='ACTIVE'"));
            registry.gauge("commerce.inventory.reserved", List.of(), jdbc,
                    db -> safeQuery(db, "select coalesce(sum(reserved_quantity),0) from inventory"));
        };
    }

    private double safeQuery(JdbcTemplate jdbc, String sql) {
        try {
            Double value = jdbc.queryForObject(sql, Double.class);
            return value != null ? value : 0.0;
        } catch (Exception ex) {
            log.debug("Failed to collect inventory metric: {}", ex.getMessage());
            return Double.NaN;
        }
    }
}
