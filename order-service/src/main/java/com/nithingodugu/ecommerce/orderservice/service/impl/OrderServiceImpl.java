package com.nithingodugu.ecommerce.orderservice.service.impl;
import com.nithingodugu.ecommerce.common.contract.inventory.*;
import com.nithingodugu.ecommerce.common.contract.product.*;
import com.nithingodugu.ecommerce.common.contract.order.*;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.orderservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.orderservice.domain.entity.*;
import com.nithingodugu.ecommerce.orderservice.domain.enums.OrderStatus;
import com.nithingodugu.ecommerce.orderservice.dto.*;
import com.nithingodugu.ecommerce.orderservice.repository.OrderRepository;
import com.nithingodugu.ecommerce.orderservice.outbox.entity.*;
import com.nithingodugu.ecommerce.orderservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.orderservice.service.OrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import lombok.RequiredArgsConstructor;
import java.util.*;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {
 private final OrderRepository orders;
 private final OutboxEventRepository outbox;
 private final RemoteOperations remote;
 private final com.fasterxml.jackson.databind.ObjectMapper mapper;
 private final org.springframework.transaction.PlatformTransactionManager transactionManager;
 private final TransactionLocks locks;

 public OrderResponse createOrder(String userId,CreateOrderRequest request) {
  if(userId==null || request.items()==null || request.items().isEmpty()) throw new IllegalArgumentException("Missing order details");
  var quantities=new TreeMap<String,Integer>();
  for(var item:request.items()) {
   if(item.productId()==null || item.quantity()==null || item.quantity()<1 || item.quantity()>10000) throw new IllegalArgumentException("Invalid item");
   quantities.merge(item.productId(),item.quantity(),Math::addExact);
  }
  String key=request.idempotencyKey()==null?UUID.randomUUID().toString():request.idempotencyKey();
  String orderId="ORD-"+UUID.nameUUIDFromBytes((userId+":"+key).getBytes(StandardCharsets.UTF_8));
  String address=json(request.address());
  String hash=quantities.toString()+"|"+address;
  var tx=new TransactionTemplate(transactionManager);
  // Persist intent before reserving stock, so expiry can always compensate an interrupted checkout.
  tx.executeWithoutResult(status->{
   locks.lock("order:"+orderId);
   var previous=orders.findByOrderId(orderId);
   if(previous.isPresent()) {
    if(!Objects.equals(previous.get().getRequestHash(),hash)) throw new IllegalStateException("Idempotency key reused for different order");
    return;
   }
   var pricing=remote.getPricing(new ProductsPricingRequest(quantities.entrySet().stream().map(i->new ProductPricingItem(i.getKey(),i.getValue())).toList()));
   if(pricing.status()!=ProductsPricingStatus.VERIFIED) throw new IllegalArgumentException("Products unavailable");
   var order=new Order();order.setOrderId(orderId);order.setUserId(userId);order.setRequestHash(hash);
   order.setDeliveryAddress(address);order.setTotalAmount(pricing.totalAmount());order.setOrderStatus(OrderStatus.CREATED);
   pricing.items().forEach(product->{var item=new OrderItem();item.setProductId(product.productId());item.setProductName(product.name());item.setPrice(product.unitPrice());item.setQuantity(product.quantity());order.addOrderItem(item);});
   orders.save(order);
  });
  return tx.execute(status->{
   locks.lock("order:"+orderId);var order=require(orderId);
   if(order.getOrderStatus()==OrderStatus.CREATED) {
    var response=remote.reserveInventory(new InventoryReservationRequest(orderId,quantities.entrySet().stream().map(i->new InventoryReservationItem(i.getKey(),i.getValue())).toList()));
    if(response.status()!=InventoryReservationResult.SUCCESS) throw new IllegalStateException("Stock reservation unavailable");
    order.setOrderStatus(OrderStatus.PENDING);
   }
   return response(order);
  });
 }
 @Transactional
 public OrderResponse cancelOrder(String userId,String orderId) {
  locks.lock("order:"+orderId);var order=owned(userId,orderId);
  if(order.getOrderStatus()==OrderStatus.CANCELLED || order.getOrderStatus()==OrderStatus.FAILED) return response(order);
  order.setOrderStatus(OrderStatus.CANCELLED);cancelEvent(order,"order.cancelled");return response(order);
 }
 @Transactional(readOnly=true)
 public OrderResponse getOrder(String userId,String orderId){return response(owned(userId,orderId));}
 @Transactional(readOnly=true)
 public List<OrderResponse> getMyOrders(String userId){return orders.findByUserId(userId).stream().map(this::response).toList();}
 @Transactional(readOnly=true)
 public OrderDetailsResponse getInternalOrderDetails(String userId,String orderId){
  var order=orders.findByOrderIdAndUserId(orderId,userId).orElse(null);
  return order==null?new OrderDetailsResponse(OrderDetailsStatus.INVALID,"Invalid order",null,null):new OrderDetailsResponse(OrderDetailsStatus.SUCCESS,order.getOrderStatus().name(),order.getTotalAmount(),order.getOrderStatus().name());
 }
 @Transactional
 public void processPaymentSuccessOrder(String orderId){
  locks.lock("order:"+orderId);var order=require(orderId);
  if(order.getOrderStatus()==OrderStatus.CONFIRMED) return;
  if(order.getOrderStatus()!=OrderStatus.PENDING) {cancelEvent(order,"order.cancelled");return;}
  order.setOrderStatus(OrderStatus.CONFIRMED);event(orderId,"order.confirmed",new OrderConfirmedEvent(orderId));
 }
 @Transactional
 public void processPaymentFailedOrder(String orderId){
  locks.lock("order:"+orderId);var order=require(orderId);
  if(order.getOrderStatus()!=OrderStatus.PENDING && order.getOrderStatus()!=OrderStatus.CREATED) return;
  order.setOrderStatus(OrderStatus.FAILED);cancelEvent(order,"order.failed");
 }
 private Order require(String id){return orders.findByOrderId(id).orElseThrow(()->new IllegalArgumentException("Order not found"));}
 private Order owned(String user,String id){return orders.findByOrderIdAndUserId(id,user).orElseThrow(()->new IllegalArgumentException("Order not found"));}
 private void cancelEvent(Order order,String topic){
  var e=new OrderCancelledEvent();e.setOrderId(order.getOrderId());e.setAmountPaid(order.getTotalAmount());e.setItems(order.getOrderItems().stream().map(i->new OrderItemEvent(i.getProductId(),i.getQuantity())).toList());event(order.getOrderId(),topic,e);
 }
 private void event(String id,String topic,Object body){
  var e=new OutboxEvent();e.setEventId(UUID.randomUUID().toString());e.setAggregateType("Order");e.setAggregateId(id);e.setTopic(topic);e.setPayload(json(body));e.setStatus(OutboxStatus.PENDING);e.setRequestId(org.slf4j.MDC.get("requestId"));outbox.save(e);
 }
 private String json(Object value){try{return mapper.writeValueAsString(value);}catch(Exception ex){throw new IllegalArgumentException("Cannot serialize order",ex);}}
 private OrderResponse response(Order o){return new OrderResponse(o.getOrderId(),o.getOrderStatus().name(),o.getTotalAmount(),o.getOrderItems().stream().map(i->new OrderItemResponse(i.getProductId(),i.getProductName(),i.getPrice(),i.getQuantity())).toList(),o.getCreatedAt(),o.getDeliveryAddress());}
}
