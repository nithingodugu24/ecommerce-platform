package com.nithingodugu.ecommerce.inventoryservice.config;
@org.springframework.stereotype.Component
@lombok.RequiredArgsConstructor
public class Inbox {
 private final org.springframework.jdbc.core.JdbcTemplate jdbc;
 @org.springframework.transaction.annotation.Transactional
 public void consume(String id,Runnable action) {
  if(id==null || id.isBlank()) throw new IllegalArgumentException("Missing event id");
  int inserted=jdbc.update("insert into processed_events(event_id, processed_at) values (?, current_timestamp) on conflict do nothing",id);
  if(inserted==1) action.run();
 }
}
