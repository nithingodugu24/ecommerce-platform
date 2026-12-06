package com.nithingodugu.ecommerce.inventoryservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class Inbox {

    private final JdbcTemplate jdbc;

    @Transactional
    public void consume(String eventId, Runnable action) {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("Missing event id");
        }
        int inserted = jdbc.update(
                "insert into processed_events(event_id, processed_at) values (?, current_timestamp) on conflict do nothing",
                eventId
        );
        if (inserted == 1) {
            action.run();
        }
    }
}
