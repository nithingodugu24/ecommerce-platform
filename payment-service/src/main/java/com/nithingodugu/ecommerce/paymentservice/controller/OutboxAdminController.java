package com.nithingodugu.ecommerce.paymentservice.controller;

import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.paymentservice.outbox.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/admin/outbox/payment-service")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class OutboxAdminController {

    private final OutboxEventRepository repository;

    @GetMapping("/failed")
    @Transactional(readOnly = true)
    public List<OutboxEvent> listFailed() {
        return repository.findTop100ByStatusOrderByCreatedAtDesc(OutboxStatus.FAILED);
    }

    @PostMapping("/{id}/replay")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replay(@PathVariable Long id) {
        OutboxEvent event = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Outbox event not found"));
        if (event.getStatus() != OutboxStatus.FAILED) {
            throw new IllegalStateException("Only failed events can be replayed");
        }
        event.setRetryCount(0);
        event.setNextAttemptAt(null);
        event.setStatus(OutboxStatus.PENDING);
        repository.save(event);
    }
}
