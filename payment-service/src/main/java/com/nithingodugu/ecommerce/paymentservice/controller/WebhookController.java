package com.nithingodugu.ecommerce.paymentservice.controller;

import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class WebhookController {

    private final PaymentService service;

    @PostMapping("/payments/webhook")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void webhook(
            @RequestBody byte[] rawBody,
            @RequestHeader(value = "Stripe-Signature", required = false) String signature
    ) {
        if (signature == null || signature.isBlank()) {
            throw new IllegalArgumentException("Missing Stripe-Signature header");
        }
        service.handleProviderWebhook(rawBody, signature);
    }
}
