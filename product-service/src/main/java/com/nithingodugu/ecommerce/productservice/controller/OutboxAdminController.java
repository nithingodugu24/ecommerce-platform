package com.nithingodugu.ecommerce.productservice.controller;
@org.springframework.web.bind.annotation.RestController
@org.springframework.web.bind.annotation.RequestMapping("/admin/outbox/product-service")
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
@lombok.RequiredArgsConstructor
public class OutboxAdminController {
 private final com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository repository;
 @org.springframework.web.bind.annotation.PostMapping("/{id}/replay")
 @org.springframework.transaction.annotation.Transactional
 public void replay(@org.springframework.web.bind.annotation.PathVariable Long id) {
  var event=repository.findById(id).orElseThrow();
  if(event.getStatus()!=com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxStatus.FAILED) throw new IllegalStateException("Only failed events can be replayed");
  event.setRetryCount(0);event.setNextAttemptAt(null);event.setStatus(com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxStatus.PENDING);
 }
}
