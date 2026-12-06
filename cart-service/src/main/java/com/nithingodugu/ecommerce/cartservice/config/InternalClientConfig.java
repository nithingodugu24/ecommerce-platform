package com.nithingodugu.ecommerce.cartservice.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InternalClientConfig {

    @Bean
    public RequestInterceptor internalKeyInterceptor(@Value("${security.internal-key}") String key) {
        return template -> template.header("X-Internal-Key", key);
    }
}
