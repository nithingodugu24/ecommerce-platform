package com.nithingodugu.ecommerce.inventoryservice.scheduler;

import com.nithingodugu.ecommerce.inventoryservice.domain.enums.ReservationStatus;
import com.nithingodugu.ecommerce.inventoryservice.repository.InventoryReservationRepository;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationExpiryScheduler {

    private static final int BATCH_SIZE = 50;

    private final InventoryReservationRepository reservationRepository;
    private final InventoryService inventoryService;

    @Scheduled(fixedDelayString = "${inventory.expiry-sweep-interval-ms:120000}")
    public void expireOrphanedReservations() {
        // Conservative grace buffer so normal order-service expiry/confirmation finishes first.
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(15);
        List<String> orderIds = reservationRepository.findExpiredOrderIds(
                ReservationStatus.RESERVED,
                cutoff,
                PageRequest.of(0, BATCH_SIZE)
        );

        for (String orderId : orderIds) {
            try {
                inventoryService.expireReservation(orderId);
            } catch (Exception ex) {
                log.error("Failed to expire inventory reservation",
                        kv("orderId", orderId),
                        kv("error", ex.getMessage()),
                        ex);
            }
        }
    }
}
