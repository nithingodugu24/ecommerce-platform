package com.nithingodugu.ecommerce.authservice.scheduler;

import com.nithingodugu.ecommerce.authservice.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupScheduler {

    private final RefreshTokenRepository refreshTokenRepository;

    @Scheduled(fixedDelayString = "${auth.token-cleanup-interval-ms:3600000}")
    @Transactional
    public void purgeExpiredTokens() {
        Instant now = Instant.now();
        int deleted = refreshTokenRepository.deleteExpiredTokens(now, now.minus(Duration.ofDays(1)));
        if (deleted > 0) {
            log.info("Purged expired refresh tokens", kv("deletedCount", deleted));
        }
    }
}
