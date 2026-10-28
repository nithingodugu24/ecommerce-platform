package com.nithingodugu.ecommerce.paymentservice.config;
@org.springframework.context.annotation.Configuration
public class InternalClientConfig {
 @org.springframework.context.annotation.Bean
 public feign.RequestInterceptor internalCredentials(@org.springframework.beans.factory.annotation.Value("${security.internal-key}") String key){return request->request.header("X-Internal-Key",key);}
}
