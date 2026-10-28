package com.nithingodugu.ecommerce.inventoryservice.config;
@org.springframework.stereotype.Component
@lombok.RequiredArgsConstructor
public class TransactionLocks {
 private final jakarta.persistence.EntityManager entityManager;
 public void lock(String key) {
  entityManager.createNativeQuery("select 1 from pg_advisory_xact_lock(hashtextextended(:key, 0))")
    .setParameter("key", key).getSingleResult();
 }
}
