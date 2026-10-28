package com.nithingodugu.ecommerce.paymentservice.scheduler;
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="app.scheduling.enabled",havingValue="true",matchIfMissing=true)
@org.springframework.stereotype.Component
@lombok.RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class RefundScheduler {
 private final com.nithingodugu.ecommerce.paymentservice.repository.PaymentRespository repository;
 private final com.nithingodugu.ecommerce.paymentservice.service.impl.PaymentServiceImpl service;
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=60000)
 public void retry(){for(var payment:repository.findByStatus(com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus.REFUND_PENDING)){
  try{service.refundPending(payment.getPaymentId());}catch(Exception ex){log.warn("Refund retry pending for {}",payment.getPaymentId());}
 }}
}
