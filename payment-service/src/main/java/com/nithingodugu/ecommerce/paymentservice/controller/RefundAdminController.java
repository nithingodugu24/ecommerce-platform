package com.nithingodugu.ecommerce.paymentservice.controller;
@org.springframework.web.bind.annotation.RestController
@org.springframework.web.bind.annotation.RequestMapping("/admin/refunds")
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
@lombok.RequiredArgsConstructor
public class RefundAdminController {
 private final com.nithingodugu.ecommerce.paymentservice.service.impl.PaymentServiceImpl service;
 @org.springframework.web.bind.annotation.PostMapping("/{id}/retry")
 public void retry(@org.springframework.web.bind.annotation.PathVariable String id){service.retryFailedRefund(id);}
}
