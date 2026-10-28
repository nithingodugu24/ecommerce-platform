package com.nithingodugu.ecommerce.paymentservice.controller;
@org.springframework.web.bind.annotation.RestController
@lombok.RequiredArgsConstructor
public class WebhookController {
 private final com.nithingodugu.ecommerce.paymentservice.service.PaymentService service;
 @org.springframework.web.bind.annotation.PostMapping("/payments/webhook")
 public void webhook(@org.springframework.web.bind.annotation.RequestBody String body,
  @org.springframework.web.bind.annotation.RequestHeader("Stripe-Signature") String signature){service.handleProviderWebhook(body,signature);}
}
