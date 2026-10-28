package com.nithingodugu.ecommerce.paymentservice.service.impl;
import com.nithingodugu.ecommerce.paymentservice.domain.entity.Payment;
import com.nithingodugu.ecommerce.paymentservice.domain.enums.PaymentStatus;
import com.nithingodugu.ecommerce.paymentservice.dto.*;
import com.nithingodugu.ecommerce.paymentservice.repository.PaymentRespository;
import com.nithingodugu.ecommerce.paymentservice.service.PaymentService;
import com.nithingodugu.ecommerce.paymentservice.client.OrderClient;
import com.nithingodugu.ecommerce.paymentservice.config.*;
import com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.*;
import com.nithingodugu.ecommerce.paymentservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.common.event.*;
import com.nithingodugu.ecommerce.common.contract.order.OrderDetailsStatus;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
@org.springframework.stereotype.Service
@lombok.RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
 private final PaymentRespository payments;
 private final OrderClient orderClient;
 private final OutboxEventRepository outbox;
 private final com.fasterxml.jackson.databind.ObjectMapper mapper;
 private final TransactionLocks locks;
 private final StripeProvider stripe;
 private final Inbox inbox;
 @Transactional
 public PaymentCreateResponse pay(String orderId,String userId){
  locks.lock("payment:"+orderId);
  var details=orderClient.getOrderDetails(userId,orderId);
  if(details.status()!=OrderDetailsStatus.SUCCESS || !"PENDING".equals(details.orderStatus()))throw new IllegalStateException("Order is not payable");
  var payment=payments.findByOrderId(orderId).orElseGet(()->{
   var created=new Payment();created.setPaymentId(UUID.nameUUIDFromBytes(orderId.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());created.setOrderId(orderId);created.setUserId(userId);created.setAmount(details.amount());created.setStatus(PaymentStatus.PENDING);return created;
  });
  if(!Objects.equals(payment.getUserId(),userId) || payment.getStatus()!=PaymentStatus.PENDING)throw new IllegalStateException("Payment is closed");
  if(payment.getGatewayUrl()==null){
   var session=stripe.checkout(payment.getPaymentId(),orderId,payment.getAmount());
   payment.setProviderSession(session.path("id").asText());payment.setGatewayUrl(session.path("url").asText());
  }
  payments.save(payment);return response(payment);
 }
 public void handleProviderWebhook(String body,String signature){
  var event=stripe.verify(body,signature);
  inbox.consume("stripe:"+event.path("id").asText(),()->{
   String type=event.path("type").asText();var object=event.path("data").path("object");
   if(type.startsWith("checkout.session.")){
    String paymentId=object.path("client_reference_id").asText();
    var orderId=payments.orderIdForPayment(paymentId).orElseThrow(()->new IllegalStateException("Payment not ready"));
    locks.lock("payment:"+orderId);var payment=payments.findByPaymentId(paymentId).orElseThrow();
    if(!Objects.equals(payment.getProviderSession(),object.path("id").asText()))throw new IllegalArgumentException("Wrong payment session");
    boolean success=(type.equals("checkout.session.completed") || type.equals("checkout.session.async_payment_succeeded")) && object.path("payment_status").asText().equals("paid");
    if(success){
     if(object.path("amount_total").asLong()!=payment.getAmount().movePointRight(2).longValueExact() || !"inr".equals(object.path("currency").asText()))throw new IllegalArgumentException("Payment amount mismatch");
     if(payment.getStatus()==PaymentStatus.AUTHORIZED || payment.getStatus()==PaymentStatus.REFUNDED || payment.getStatus()==PaymentStatus.REFUND_PENDING)return;
     payment.setProviderReference(object.path("payment_intent").asText());
     payment.setStatus(payment.isCancelRequested()?PaymentStatus.REFUND_PENDING:PaymentStatus.AUTHORIZED);
     if(!payment.isCancelRequested())event(payment,"payment.authorized",new PaymentAuthorizedEvent(payment.getOrderId()));
    }else if(type.equals("checkout.session.expired") || type.equals("checkout.session.async_payment_failed"))fail(payment,"PROVIDER_FAILED");
   }
  });
 }
 @Transactional
 public void processPaymentFailed(Payment detached,String reference,String error){
  locks.lock("payment:"+detached.getOrderId());var payment=payments.findByPaymentId(detached.getPaymentId()).orElseThrow();fail(payment,error);
 }
 private void fail(Payment payment,String error){
  if(payment.getStatus()!=PaymentStatus.PENDING)return;payment.setStatus(PaymentStatus.FAILED);payment.setErrorCode(error);payment.setCancelRequested(true);
  event(payment,"payment.failed",new PaymentFailedEvent(payment.getOrderId(),error));
 }
 @Transactional(readOnly=true)
 public PaymentCreateResponse getPayment(String id,String userId){
  var payment=payments.findByPaymentId(id).filter(p->Objects.equals(p.getUserId(),userId)).orElseThrow(()->new IllegalArgumentException("Payment not found"));return response(payment);
 }
 @Transactional
 public void processRefund(OrderCancelledEvent cancellation){
  locks.lock("payment:"+cancellation.getOrderId());
  var payment=payments.findByOrderId(cancellation.getOrderId()).orElseGet(()->{
   var tombstone=new Payment();tombstone.setPaymentId(UUID.nameUUIDFromBytes(cancellation.getOrderId().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());tombstone.setOrderId(cancellation.getOrderId());tombstone.setAmount(cancellation.getAmountPaid());tombstone.setStatus(PaymentStatus.CANCELLED);return tombstone;
  });
  payment.setCancelRequested(true);
  if(payment.getStatus()==PaymentStatus.AUTHORIZED)payment.setStatus(PaymentStatus.REFUND_PENDING);
  else if(payment.getStatus()==PaymentStatus.PENDING)payment.setStatus(PaymentStatus.CANCELLED);
  payments.save(payment);
 }
 @Transactional
 public void refundPending(String id){
  var orderId=payments.orderIdForPayment(id).orElseThrow();locks.lock("payment:"+orderId);
  var payment=payments.findByPaymentId(id).orElseThrow();if(payment.getStatus()!=PaymentStatus.REFUND_PENDING)return;
  var refund=payment.getRefundId()==null?stripe.refund(payment.getPaymentId()+(payment.getRefundAttempt()==0?"":"-retry-"+payment.getRefundAttempt()),payment.getProviderReference()):stripe.getRefund(payment.getRefundId());payment.setRefundId(refund.path("id").asText());
  switch(refund.path("status").asText()){
   case "succeeded"->payment.setStatus(PaymentStatus.REFUNDED);
   case "failed","canceled"->payment.setStatus(PaymentStatus.REFUND_FAILED);
   default->{} // scheduled reconciliation retries the same idempotent provider request
  }
 }
 @Transactional
 public void retryFailedRefund(String id){
  var orderId=payments.orderIdForPayment(id).orElseThrow();locks.lock("payment:"+orderId);
  var payment=payments.findByPaymentId(id).orElseThrow();
  if(payment.getStatus()!=PaymentStatus.REFUND_FAILED)throw new IllegalStateException("Refund is not failed");
  payment.setRefundAttempt(payment.getRefundAttempt()+1);payment.setRefundId(null);payment.setStatus(PaymentStatus.REFUND_PENDING);
 }
 private PaymentCreateResponse response(Payment p){return new PaymentCreateResponse(p.getOrderId(),p.getPaymentId(),p.getGatewayUrl());}
 private void event(Payment payment,String topic,Object body){try{
  var event=new OutboxEvent();event.setEventId(UUID.randomUUID().toString());event.setAggregateType("Payment");event.setAggregateId(payment.getOrderId());event.setTopic(topic);event.setPayload(mapper.writeValueAsString(body));event.setStatus(OutboxStatus.PENDING);event.setRequestId(org.slf4j.MDC.get("requestId"));outbox.save(event);
 }catch(Exception ex){throw new IllegalStateException("Cannot save payment event",ex);}}
}
