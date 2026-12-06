package com.nithingodugu.ecommerce.inventoryservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
@RequiredArgsConstructor
public class TransactionLocks {

    private final JdbcTemplate jdbc;

    public void lock(String key) {
        jdbc.execute("SELECT pg_advisory_xact_lock(" + hash(key) + ")");
    }

    private long hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest).getLong();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute lock key", ex);
        }
    }
}
