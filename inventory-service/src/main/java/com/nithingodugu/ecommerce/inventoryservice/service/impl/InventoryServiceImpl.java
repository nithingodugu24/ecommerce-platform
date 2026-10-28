package com.nithingodugu.ecommerce.inventoryservice.service.impl;
import com.nithingodugu.ecommerce.common.contract.inventory.*;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.inventoryservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.*;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.*;
import com.nithingodugu.ecommerce.inventoryservice.dto.*;
import com.nithingodugu.ecommerce.inventoryservice.repository.*;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class InventoryServiceImpl implements InventoryService {
 private final InventoryRepository inventoryRepository;
 private final InventoryReservationRepository inventoryReservationRepository;
 private final TransactionLocks locks;

 public InventoryReservationResponse reservation(InventoryReservationRequest request) {
  if (request.orderId() == null || request.orderId().isBlank() || request.items() == null || request.items().isEmpty() || request.items().size()>100)
   throw new IllegalArgumentException("Invalid reservation");
  var quantities = new TreeMap<String,Integer>();
  for (var item : request.items()) {
   if (item.productId()==null || item.productId().isBlank() || item.quantity()==null || item.quantity()<1 || item.quantity()>10000)
    throw new IllegalArgumentException("Invalid reservation item");
   quantities.merge(item.productId(),item.quantity(),Math::addExact);
  }
  locks.lock("reservation:"+request.orderId());
  var previous=inventoryReservationRepository.findByOrderId(request.orderId());
  if(previous.isPresent()) {
   var existing=previous.get(); var stored=new TreeMap<String,Integer>();
   existing.getItems().forEach(i->stored.put(i.getProductId(),i.getQuantity()));
   if (!stored.equals(quantities)) throw new IllegalStateException("Reservation key reused for different items");
   if(existing.getStatus()!=ReservationStatus.RESERVED && existing.getStatus()!=ReservationStatus.COMMITTED)
    throw new IllegalStateException("Reservation is closed");
   return new InventoryReservationResponse(InventoryReservationResult.SUCCESS,"Already reserved");
  }
  var reservation=new InventoryReservation();
  for(var item:quantities.entrySet()) {
   if(inventoryRepository.reserveStock(item.getKey(),item.getValue())!=1)
    throw new IllegalStateException("Insufficient stock for "+item.getKey());
   reservation.addItem(item.getKey(),item.getValue());
  }
  reservation.setOrderId(request.orderId()); reservation.setStatus(ReservationStatus.RESERVED);
  reservation.setExpiresAt(LocalDateTime.now().plusMinutes(30));
  inventoryReservationRepository.save(reservation);
  return new InventoryReservationResponse(InventoryReservationResult.SUCCESS,"Reserved");
 }
 public void handleProductCreated(ProductCreatedEvent event) {
  locks.lock("product:"+event.getProductId());
  if(inventoryRepository.existsByProductId(event.getProductId())) return;
  if(event.getInitialQuantity()<0) throw new IllegalArgumentException("Negative stock");
  var inventory=new Inventory(); inventory.setProductId(event.getProductId());
  inventory.setAvailableQuantity(event.getInitialQuantity()); inventoryRepository.save(inventory);
 }
 public void handleProductDeleted(ProductDeletedEvent event) {
  locks.lock("product:"+event.getProductId());
  inventoryRepository.findForUpdate(event.getProductId()).ifPresent(i->i.setStatus(InventoryStatus.INACTIVE));
 }
 public void processOrderCancelled(OrderCancelledEvent event) {
  locks.lock("reservation:"+event.getOrderId());
  var reservation=inventoryReservationRepository.findByOrderId(event.getOrderId()).orElse(null);
  // Keep a tombstone so a delayed reserve cannot resurrect a cancelled order.
  if(reservation==null) {
   reservation=new InventoryReservation();reservation.setOrderId(event.getOrderId());
   reservation.setExpiresAt(LocalDateTime.now());reservation.setStatus(ReservationStatus.RELEASED);
   inventoryReservationRepository.save(reservation);return;
  }
  if(reservation.getStatus()==ReservationStatus.RELEASED || reservation.getStatus()==ReservationStatus.EXPIRED) return;
  boolean sold=reservation.getStatus()==ReservationStatus.COMMITTED;
  var items=new ArrayList<>(reservation.getItems());items.sort(Comparator.comparing(ReservationItem::getProductId));
  for(var item:items) {
   int updated=sold?inventoryRepository.returnSoldStock(item.getProductId(),item.getQuantity()):inventoryRepository.releaseStock(item.getProductId(),item.getQuantity());
   if(updated!=1) throw new IllegalStateException("Stock release failed");
  }
  reservation.setStatus(ReservationStatus.RELEASED);
 }
 public void confirm(String orderId) {
  locks.lock("reservation:"+orderId);
  var reservation=inventoryReservationRepository.findByOrderId(orderId).orElseThrow();
  if(reservation.getStatus()==ReservationStatus.COMMITTED) return;
  if(reservation.getStatus()!=ReservationStatus.RESERVED) return; // cancellation wins over a delayed confirmation
  var items=new ArrayList<>(reservation.getItems());items.sort(Comparator.comparing(ReservationItem::getProductId));
  for(var item:items) if(inventoryRepository.consumeStock(item.getProductId(),item.getQuantity())!=1)
   throw new IllegalStateException("Stock confirmation failed");
  reservation.setStatus(ReservationStatus.COMMITTED);
 }
 public InventoryResponseDto getInventory(String productId) {
  return response(inventoryRepository.findAnyByProductId(productId).orElseThrow());
 }
 public InventoryResponseDto updateInventory(String productId,InventoryUpdateRequestDto request) {
  if(request.availableQuantity()==null || request.availableQuantity()<0) throw new IllegalArgumentException("Invalid stock");
  var inventory=inventoryRepository.findForUpdate(productId).orElseThrow();
  inventory.setAvailableQuantity(request.availableQuantity()); return response(inventory);
 }
 private InventoryResponseDto response(Inventory i) {
  return new InventoryResponseDto(i.getProductId(),i.getAvailableQuantity(),i.getReservedQuantity(),i.getStatus());
 }
}
