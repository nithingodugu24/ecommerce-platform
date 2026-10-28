package com.nithingodugu.ecommerce.apigateway;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GatewaySecurityTest {
 @Test void removesForgedIdentityOnPublicRoutes(){
  var filter=new com.nithingodugu.ecommerce.apigateway.filter.JwtAuthenticationFilter(org.mockito.Mockito.mock(com.nithingodugu.ecommerce.apigateway.security.jwt.JwtUtil.class));
  org.springframework.test.util.ReflectionTestUtils.setField(filter,"publicEndpoints",java.util.List.of("/auth","/products","/payments/webhook"));
  org.springframework.test.util.ReflectionTestUtils.setField(filter,"internalKey","trusted-key");
  var exchange=org.springframework.mock.web.server.MockServerWebExchange.from(org.springframework.mock.http.server.reactive.MockServerHttpRequest.get("/products").header("X-USER-ID","forged").header("X-USER-ROLE","ADMIN").header("X-Internal-Key","forged"));
  filter.filter(exchange,forwarded->{assertNull(forwarded.getRequest().getHeaders().getFirst("X-USER-ID"));assertNull(forwarded.getRequest().getHeaders().getFirst("X-USER-ROLE"));assertEquals("trusted-key",forwarded.getRequest().getHeaders().getFirst("X-Internal-Key"));return reactor.core.publisher.Mono.empty();}).block();
 }
}
