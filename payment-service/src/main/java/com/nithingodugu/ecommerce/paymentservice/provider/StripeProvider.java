package com.nithingodugu.ecommerce.paymentservice.provider;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.MessageDigest;
@org.springframework.stereotype.Component
public class StripeProvider {
 private final ObjectMapper mapper;
 private final String key,webhookSecret,site;
 private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
 public StripeProvider(ObjectMapper mapper,@org.springframework.beans.factory.annotation.Value("${stripe.secret-key:}") String key,
  @org.springframework.beans.factory.annotation.Value("${stripe.webhook-secret:}") String webhookSecret,
  @org.springframework.beans.factory.annotation.Value("${app.site-url:http://localhost:3000}") String site){this.mapper=mapper;this.key=key;this.webhookSecret=webhookSecret;this.site=site;}
 public JsonNode checkout(String paymentId,String orderId,java.math.BigDecimal amount){
  var data=new LinkedHashMap<String,String>();data.put("mode","payment");data.put("success_url",site+"/?payment=returned");data.put("cancel_url",site+"/?payment=cancelled");
  data.put("client_reference_id",paymentId);data.put("metadata[paymentId]",paymentId);
  data.put("line_items[0][price_data][currency]","inr");data.put("line_items[0][price_data][unit_amount]",Long.toString(amount.movePointRight(2).longValueExact()));
  data.put("line_items[0][price_data][product_data][name]","Order "+orderId);data.put("line_items[0][quantity]","1");
  return post("checkout/sessions",data,"checkout-"+paymentId);
 }
 public JsonNode getRefund(String id){
  try{var request=HttpRequest.newBuilder(URI.create("https://api.stripe.com/v1/refunds/"+encode(id))).timeout(Duration.ofSeconds(15)).header("Authorization","Bearer "+key).GET().build();
   var response=client.send(request,HttpResponse.BodyHandlers.ofString());if(response.statusCode()/100!=2)throw new IllegalStateException("Refund lookup failed");return mapper.readTree(response.body());
  }catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException("Refund lookup interrupted",ex);}catch(java.io.IOException ex){throw new IllegalStateException("Refund lookup failed",ex);}
 }
 public JsonNode refund(String paymentId,String intent){return post("refunds",Map.of("payment_intent",intent),"refund-"+paymentId);}
 private JsonNode post(String path,Map<String,String> data,String idempotency){
  if(!key.startsWith("sk_test_")) throw new IllegalStateException("Configure a Stripe test secret key");
  var body=data.entrySet().stream().map(e->encode(e.getKey())+"="+encode(e.getValue())).collect(java.util.stream.Collectors.joining("&"));
  try {
   var request=HttpRequest.newBuilder(URI.create("https://api.stripe.com/v1/"+path)).timeout(Duration.ofSeconds(15))
    .header("Authorization","Bearer "+key).header("Idempotency-Key",idempotency).header("Content-Type","application/x-www-form-urlencoded")
    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
   var response=client.send(request,HttpResponse.BodyHandlers.ofString());
   if(response.statusCode()/100!=2) throw new IllegalStateException("Payment provider request failed");
   return mapper.readTree(response.body());
  } catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException("Payment provider interrupted",ex);}
  catch(java.io.IOException ex){throw new IllegalStateException("Payment provider unavailable",ex);}
 }
 private String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8);}
 public JsonNode verify(String body,String signature){
  if(webhookSecret.isBlank() || signature==null) throw new IllegalArgumentException("Missing webhook signature configuration");
  try {
   String timestamp=null;var signatures=new ArrayList<String>();
   for(var part:signature.split(",")){var pair=part.split("=",2);if(pair.length!=2)continue;if(pair[0].equals("t"))timestamp=pair[1];if(pair[0].equals("v1"))signatures.add(pair[1]);}
   if(timestamp==null || Math.abs(Instant.now().getEpochSecond()-Long.parseLong(timestamp))>300)throw new IllegalArgumentException("Expired webhook");
   var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
   var expected=mac.doFinal((timestamp+"."+body).getBytes(StandardCharsets.UTF_8));
   boolean valid=false;for(var candidate:signatures)if(MessageDigest.isEqual(expected,HexFormat.of().parseHex(candidate)))valid=true;
   if(!valid)throw new IllegalArgumentException("Invalid webhook signature");
   var event=mapper.readTree(body);if(event.path("id").asText().isBlank())throw new IllegalArgumentException("Missing event id");if(event.path("livemode").asBoolean())throw new IllegalArgumentException("Live payments are disabled");return event;
  }catch(IllegalArgumentException ex){throw ex;}catch(Exception ex){throw new IllegalArgumentException("Invalid webhook",ex);}
 }
}
