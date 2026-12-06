package com.nithingodugu.ecommerce.paymentservice.config;

import feign.RequestInterceptor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InternalClientConfig {

    @Bean
    public RequestInterceptor internalCredentials(@Value("${security.internal-key}") String key) {
        return request -> {
            request.header("X-Internal-Key", key);
            String requestId = MDC.get("requestId");
            if (requestId != null && !requestId.isBlank()) {
                request.header("X-Request-ID", requestId);
            }
        };
    }
}
