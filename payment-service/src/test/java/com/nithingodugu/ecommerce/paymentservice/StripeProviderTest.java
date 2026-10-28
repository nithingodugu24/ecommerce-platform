package com.nithingodugu.ecommerce.paymentservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider;
class StripeProviderTest {
 private final StripeProvider provider=new StripeProvider(new com.fasterxml.jackson.databind.ObjectMapper(),"sk_test_example","whsec_test","http://localhost:3000");
 private String signature(String body,long timestamp) throws Exception {
  var mac=javax.crypto.Mac.getInstance("HmacSHA256");mac.init(new javax.crypto.spec.SecretKeySpec("whsec_test".getBytes(java.nio.charset.StandardCharsets.UTF_8),"HmacSHA256"));
  return "t="+timestamp+",v1="+java.util.HexFormat.of().formatHex(mac.doFinal((timestamp+"."+body).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
 }
 @Test void verifiesRawBodyAndRejectsChanges() throws Exception {
  String body="{\"id\":\"evt_1\",\"livemode\":false}";String signature=signature(body,java.time.Instant.now().getEpochSecond());
  assertEquals("evt_1",provider.verify(body,signature).path("id").asText());
  assertThrows(IllegalArgumentException.class,()->provider.verify(body+" ",signature));
 }
 @Test void rejectsOldSignedEvents() throws Exception {
  String body="{}";String signature=signature(body,java.time.Instant.now().minusSeconds(600).getEpochSecond());
  assertThrows(IllegalArgumentException.class,()->provider.verify(body,signature));
 }
 @Test void rejectsLiveEventsEvenWhenSigned() throws Exception {
  String body="{\"livemode\":true}";String signature=signature(body,java.time.Instant.now().getEpochSecond());
  assertThrows(IllegalArgumentException.class,()->provider.verify(body,signature));
 }
}
